package com.sky.service.impl;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import javax.annotation.PreDestroy;

import cn.dev33.satoken.stp.StpUtil;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sky.ai.tool.AiToolExecutor;
import com.sky.ai.tool.AiAccess;
import com.sky.mapper.PermissionMapper;
import com.sky.ai.DeepSeekRequestFactory;
import com.sky.ai.stream.AiStreamRegistry;
import com.sky.config.AiProperties;
import com.sky.constant.MessageConstant;
import com.sky.dto.AiChatMessage;
import com.sky.dto.AiChatRequestDTO;
import com.sky.exception.BaseException;
import com.sky.service.AiChatLogService;
import com.sky.service.AiChatService;
import com.sky.vo.AiChatCacheVO;
import com.sky.vo.AiChatResultVO;
import com.sky.vo.AiToolStepVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResponseErrorHandler;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class AiChatServiceImpl implements AiChatService {

    private static final Logger log = LoggerFactory.getLogger(AiChatServiceImpl.class);

    private static final String KEY_PREFIX = "ai:chat:";
    private static final String CACHE_PREFIX = "ai:chat:cache:";
    private static final String SUMMARY_PREFIX = "ai:chat:summary:";
    private static final int MAX_HISTORY = 20;
    private static final int MAX_HISTORY_CHARS = 6000;
    private static final int KEEP_RECENT_AFTER_COMPACT = 6;
    private static final int MAX_TOOL_ROUNDS = 4;
    private static final int TOOL_TIMEOUT_SECONDS = 10;
    private static final long MAX_LOOP_MILLIS = 60000L;
    private static final Duration EXPIRE_TIME = Duration.ofDays(1);
    private static final Duration CACHE_TTL = Duration.ofMinutes(5);
    private static final String SYSTEM_PROMPT =
            "你是仓库管理系统的智能助手。" +
            "遇到库存、物料、供应商、订单、采购等问题时，必须优先调用工具获取真实数据，不要编造。" +
            "如果工具返回空结果，要明确告诉用户没有查询到数据。";

    private final ExecutorService toolExecutor = Executors.newFixedThreadPool(4);

    @Autowired
    private AiProperties aiProperties;

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AiToolExecutor aiToolExecutor;

    @org.springframework.beans.factory.annotation.Autowired
    private PermissionMapper permissionMapper;

    private AiAccess accessFor(Long userId) {
        return new AiAccess(userId, permissionMapper.listPermissionsByUserId(userId));
    }

    @Autowired
    private AiChatLogService aiChatLogService;

    @Autowired
    private AiStreamRegistry aiStreamRegistry;

    @Override
    public AiChatResultVO chat(AiChatRequestDTO request) throws Exception {
        if (!StringUtils.hasText(request.getMessage())) {//有文字返回true
            throw new BaseException(MessageConstant.AI_MESSAGE_NOT_EMPTY);
        }

        Long userId = StpUtil.getLoginIdAsLong();
        String sessionId = request.getSessionId();
        if (!StringUtils.hasText(sessionId)) {
            sessionId = UUID.randomUUID().toString().replace("-", "");//- `UUID.randomUUID()`：生成标准 UUID，形如 `a0b1c2d3-xxxx-xxxx-xxxx-xxxxxxxxxxxx`      .replace("-", "")`：把中间 `-` 全部删掉 生成sessionId用的
        }

        AiAccess access = accessFor(userId);
        String key = KEY_PREFIX + access.scope() + ":" + sessionId;//key是redis的建
        List<AiChatMessage> history = readHistory(key);
        boolean regenerate = Boolean.TRUE.equals(request.getRegenerate()) && removeLastAssistant(history);//`&&`：两个同时成立，`regenerate` 才是 true
        if (!regenerate) {//！regenerate为true的时候（不是重新生成）进入if
            aiChatLogService.log(userId, sessionId, "user", request.getMessage().trim(),//`trim()`：去掉字符串**开头和结尾的空格、换行、制表符**，中间空格保留
                    null, null, null, aiProperties.getModel());
        }

        String cacheKey = buildCacheKey("v3:" + access.scope(), request.getMessage().trim());
        AiChatCacheVO cached = regenerate ? null : readCache(cacheKey);//条件 ? 条件为true的值 : 条件为false的值 如果是重生成（regenerate=true），cached 赋值为 null，不读取缓存；如果不是重生成，就调用 readCache 根据 cacheKey 读取缓存里的 AI 回答结果。
        if (cached != null) {
            aiChatLogService.log(userId, sessionId, "assistant", cached.getReply(),
                    null, null, null, aiProperties.getModel());
            history.add(new AiChatMessage("user", request.getMessage().trim()));// request.getMessage().trim()代表的是用户疑问
            history.add(new AiChatMessage("assistant", cached.getReply()));//往redis里加ai回答的缓存
            writeHistory(key, tail(history, MAX_HISTORY));//writeHistory（key,value）把value写进redis，靠key查  tail只保留MAX_HISTORY条信息
            compactHistoryIfNeeded(userId, sessionId, key, history);//按需做对话摘要压缩
            return new AiChatResultVO(sessionId, cached.getReply(), cached.getSteps());
        }

        List<Map<String, Object>> messages = new ArrayList<>();//准备发给大模型的消息数组。
        messages.add(messageMap("system", SYSTEM_PROMPT + access.prompt()));//先放系统提示词，告诉 AI 角色、规则。
        String summary = readSummary(summaryKey(key));//从 Redis 取出这个会话的对话摘要
        if (StringUtils.hasText(summary)) {//如果摘要有内容，就把摘要也加到消息里，给 AI 参考旧对话。
            messages.add(messageMap("system", "[历史对话摘要] " + summary));
        }
        for (AiChatMessage historyMessage : tail(history, MAX_HISTORY - 1)) {//`for` 循环：取出最近一部分历史消息，加到消息列表（tail 控制条数，防止太长）
            messages.add(messageMap(historyMessage.getRole(), historyMessage.getContent()));
        }
        if (!regenerate) {//不是重生成，才把当前用户新提问加到messages列表发给大模型
            messages.add(messageMap("user", request.getMessage().trim()));
        }

        List<AiToolStepVO> steps = new ArrayList<>();//`steps` 用来存工具调用步骤记录。
        JsonNode message = callDeepSeek(messages, access);//把组装好的全部消息发给 DeepSeek 大模型
        int round = 0;//`round` 记录工具调用的轮次
        long loopStart = System.currentTimeMillis();//拿一个时间戳，用来计时。
        String reply = null;

        while (hasToolCalls(message) && round < MAX_TOOL_ROUNDS
                && System.currentTimeMillis() - loopStart < MAX_LOOP_MILLIS) {//在不超次数、不超时的前提下，持续处理大模型的工具调用请求。
            List<Map<String, Object>> toolCalls = new ArrayList<>();
            List<Map<String, String>> toolResults = new ArrayList<>();
            Set<String> seenToolCalls = new HashSet<>();//Set<String>这个集合里面装的是字符串，同一个字符串只能存一份  HashSet<>()一个不允许重复的数组
            boolean repeatedToolCall = false;
            JsonNode toolCallsNode = message.path("tool_calls");//从大模型返回的JSON结果里，取出`tool_calls`这一块数据，放到 `toolCallsNode` 这个 JsonNode 里

            for (JsonNode call : toolCallsNode) {
                String callId = call.path("id").asText(UUID.randomUUID().toString().replace("-", ""));//取出工具调用的 id；取不到就自动生成一个无横杠的 UUID 当 id。
                String toolName = call.path("function").path("name").asText();//拿到要调用的工具名字
                String arguments = call.path("function").path("arguments").asText("{}");//拿到工具的参数，没有参数就默认 `{}`。
                String signature = toolName + "|" + arguments.trim();//拼接签名：工具名 + 参数

                if (!seenToolCalls.add(signature)) {
                    repeatedToolCall = true;
                    break;
                }//遍历模型下发的工具调用，用【工具名 + 参数】做签名，检测有没有重复调用同一个工具，重复就标记并退出。

                Map<String, Object> toolCall = new HashMap<>();
                toolCall.put("id", callId);
                toolCall.put("type", "function");

                Map<String, Object> function = new HashMap<>();
                function.put("name", toolName);
                function.put("arguments", arguments);
                toolCall.put("function", function);
                toolCalls.add(toolCall);//把解析出来的工具信息，拼成标准格式存起来。

                String toolResult = executeToolWithTimeout(toolName, arguments, access);//arguments工具参数
                aiChatLogService.log(userId, sessionId, "tool", toolResult,//log是写日志方法
                        toolName, arguments, toolResult, aiProperties.getModel());
                Map<String, String> result = new HashMap<>();
                result.put("callId", callId);
                result.put("content", toolResult);
                toolResults.add(result);//执行工具、保存工具调用日志，把工具返回结果打包放到内存集合里，回传给 AI。

                steps.add(new AiToolStepVO(toolName, aiToolExecutor.getToolDescription(toolName)));
            }

            if (repeatedToolCall) {
                reply = "检测到模型重复调用工具，已停止执行。请换一种方式提问。";
                break;
            }

            messages.add(assistantToolCallMessage(toolCalls));
            for (Map<String, String> result : toolResults) {
                messages.add(toolResultMessage(result.get("callId"), result.get("content")));
            }
            message = callDeepSeek(messages, access);
            round++;
        }//把所有工具执行结果打包进对话，发给大模型继续思考，轮次计数加一。

        if (reply == null) {
            if (hasToolCalls(message) && System.currentTimeMillis() - loopStart >= MAX_LOOP_MILLIS) {//还在不停调用工具、并且时间已经超了，判定超时。
                reply = "Agent 执行超时，请稍后重试。";
            } else {
                reply = message.path("content").asText("");//取出大模型返回的文字内容，取不到就默认是空字符串
                if (reply.trim().isEmpty()) {//去掉首尾空格之后判断是不是空
                    reply = "我没有获取到有效回答，请换一种方式提问。";
                }
            }
        }

        aiChatLogService.log(userId, sessionId, "assistant", reply,
                null, null, null, aiProperties.getModel());

        if (regenerate) {
            history.add(new AiChatMessage("assistant", reply));
        } else {
            history.add(new AiChatMessage("user", request.getMessage().trim()));
            history.add(new AiChatMessage("assistant", reply));
        }
        writeHistory(key, tail(history, MAX_HISTORY));//把裁剪后的对话历史，覆盖写入 Redis
        compactHistoryIfNeeded(userId, sessionId, key, history);//检查对话总长度，如果太长，就触发对话摘要压缩逻辑
        writeCache(buildCacheKey("v3:" + access.scope(), request.getMessage().trim()), new AiChatCacheVO(reply, steps));//把这次回答和工具步骤存入 Redis 缓存，下次相同提问可以直接返回，不用再调用大模型把这次回答和工具步骤存入 Redis 缓存，下次相同提问可以直接返回，不用再调用大模型

        return new AiChatResultVO(sessionId, reply, steps);
    }

    @Override
    public void chatStream(AiChatRequestDTO request, SseEmitter emitter, Long userId,
                           AtomicBoolean cancelled) throws Exception {//cancelled一个取消标志
        if (!StringUtils.hasText(request.getMessage())) {
            emitSse(emitter, "error", MessageConstant.AI_MESSAGE_NOT_EMPTY);
            emitter.complete();//主动结束sse
            return;
        }//AI 流式聊天入口先校验用户消息是否为空，为空则推送一条 error 类型的 SSE 消息并关闭连接后返回。

        String sessionId = request.getSessionId();
        if (!StringUtils.hasText(sessionId)) {
            sessionId = UUID.randomUUID().toString().replace("-", "");//生成一个去掉连字符的32位随机UUID字符串作为会话ID。
        }

        boolean registered = false;
        try {
            aiStreamRegistry.register(userId, sessionId, emitter);//AiStreamRegistry 是管理活跃 AI 流的注册表  register 就是 AI 流的"入场登记员"：查重名、数人头（满 8 个就不让进）、发一张专属"叫号牌"，方便以后单独喊停。
            registered = true;
            streamChatInternal(request, emitter, userId, sessionId, cancelled);//是执行一次 AI 流式对话的核心内部方法：根据请求参数调用 AI 模型，把生成的回复以流的形式一段段推送给 emitter。
        } catch (Exception e) {
            log.error("AI 流式处理失败: {}", e.getMessage(), e);//"AI 流式处理失败: {}" 是日志模板，e.getMessage() 填充占位符记录异常信息，e 作为异常对象打印完整堆栈。
            sendStreamError(emitter, e);//把错误 e 发送（emit）给 emitter，通常是触发它的 'error' 事件做统一错误处理。
        } finally {
            if (registered) {
                aiStreamRegistry.unregister(userId, sessionId, emitter);//unregister当某个用户的某个会话的 AI 流结束时，把它从全局注册表里注销掉，防止内存泄漏和误操作。
            }
        }
    }

    private void streamChatInternal(AiChatRequestDTO request, SseEmitter emitter, Long userId,
                                    String sessionId, AtomicBoolean cancelled) throws Exception {
        AiAccess access = accessFor(userId);
        String key = KEY_PREFIX + access.scope() + ":" + sessionId;
        List<AiChatMessage> history = readHistory(key);//List 是 Java 里可变长度、有序、允许重复元素的容器，ArrayList 是它最常用的实现类。
        boolean regenerate = Boolean.TRUE.equals(request.getRegenerate()) && removeLastAssistant(history);
        if (!regenerate) {
            aiChatLogService.log(userId, sessionId, "user", request.getMessage().trim(),//trim()：去除字符串首尾空白（空格、换行、制表符）
                    null, null, null, aiProperties.getModel());
        }

        emitSse(emitter, "session", sessionId);//自定义SSE方法，通过emitter向前端推送session事件，携带sessionId。    emitter 就是 SseEmitter 实例，是这条 SSE 长连接的发送器。

        String cacheKey = buildCacheKey("v3:" + access.scope(), request.getMessage().trim());
        AiChatCacheVO cached = regenerate ? null : readCache(cacheKey);//条件 ? 条件成立的值 : 不成立的值
        if (cached != null) {
            aiChatLogService.log(userId, sessionId, "assistant", cached.getReply(),
                    null, null, null, aiProperties.getModel());
            history.add(new AiChatMessage("user", request.getMessage().trim()));
            history.add(new AiChatMessage("assistant", cached.getReply()));
            writeHistory(key, tail(history, MAX_HISTORY));
            compactHistoryIfNeeded(userId, sessionId, key, history);//压缩摘要
            emitSse(emitter, "done", new AiChatResultVO(sessionId, cached.getReply(), cached.getSteps()));//开启sse
            emitter.complete();//关闭sse
            return;
        }

        List<Map<String, Object>> messages = new ArrayList<>();
        messages.add(messageMap("system", SYSTEM_PROMPT + access.prompt()));
        String summary = readSummary(summaryKey(key));//summary摘要
        if (StringUtils.hasText(summary)) {
            messages.add(messageMap("system", "[历史对话摘要] " + summary));
        }
        for (AiChatMessage historyMessage : tail(history, MAX_HISTORY - 1)) {
            messages.add(messageMap(historyMessage.getRole(), historyMessage.getContent()));
        }
        if (!regenerate) {
            messages.add(messageMap("user", request.getMessage().trim()));
        }

        List<AiToolStepVO> steps = new ArrayList<>();
        JsonNode message = callDeepSeek(messages, access);
        int round = 0;
        long loopStart = System.currentTimeMillis();
        String reply = null;

        while (hasToolCalls(message) && round < MAX_TOOL_ROUNDS && !cancelled.get()
                && System.currentTimeMillis() - loopStart < MAX_LOOP_MILLIS) {
            List<Map<String, Object>> toolCalls = new ArrayList<>();
            List<Map<String, String>> toolResults = new ArrayList<>();
            Set<String> seenToolCalls = new HashSet<>();
            boolean repeatedToolCall = false;
            JsonNode toolCallsNode = message.path("tool_calls");

            for (JsonNode call : toolCallsNode) {
                String callId = call.path("id").asText(UUID.randomUUID().toString().replace("-", ""));
                String toolName = call.path("function").path("name").asText();
                String arguments = call.path("function").path("arguments").asText("{}");
                String signature = toolName + "|" + arguments.trim();

                if (!seenToolCalls.add(signature)) {
                    repeatedToolCall = true;
                    break;
                }

                Map<String, Object> toolCall = new HashMap<>();
                toolCall.put("id", callId);
                toolCall.put("type", "function");
                Map<String, Object> function = new HashMap<>();
                function.put("name", toolName);
                function.put("arguments", arguments);
                toolCall.put("function", function);
                toolCalls.add(toolCall);

                String toolResult = executeToolWithTimeout(toolName, arguments, access);
                aiChatLogService.log(userId, sessionId, "tool", toolResult,
                        toolName, arguments, toolResult, aiProperties.getModel());
                Map<String, String> result = new HashMap<>();
                result.put("callId", callId);
                result.put("content", toolResult);
                toolResults.add(result);

                AiToolStepVO step = new AiToolStepVO(toolName, aiToolExecutor.getToolDescription(toolName));
                steps.add(step);
                emitSse(emitter, "step", step);
            }

            if (repeatedToolCall) {
                reply = "检测到模型重复调用工具，已停止执行。请换一种方式提问。";
                break;
            }

            if (cancelled.get()) {
                return;
            }

            messages.add(assistantToolCallMessage(toolCalls));
            for (Map<String, String> result : toolResults) {
                messages.add(toolResultMessage(result.get("callId"), result.get("content")));
            }
            message = callDeepSeek(messages, access);
            round++;
        }

        if (reply == null && !cancelled.get()) {
            if (hasToolCalls(message) && System.currentTimeMillis() - loopStart >= MAX_LOOP_MILLIS) {
                reply = "Agent 执行超时，请稍后重试。";
            } else {
                reply = streamFinalAnswer(messages, emitter, cancelled);
                if (reply.trim().isEmpty()) {
                    reply = "我没有获取到有效回答，请换一种方式提问。";
                }
            }
        }

        if (cancelled.get()) {
            return;
        }

        aiChatLogService.log(userId, sessionId, "assistant", reply,
                null, null, null, aiProperties.getModel());
        if (regenerate) {
            history.add(new AiChatMessage("assistant", reply));
        } else {
            history.add(new AiChatMessage("user", request.getMessage().trim()));
            history.add(new AiChatMessage("assistant", reply));
        }
        writeHistory(key, tail(history, MAX_HISTORY));
        compactHistoryIfNeeded(userId, sessionId, key, history);
        writeCache(buildCacheKey("v3:" + access.scope(), request.getMessage().trim()), new AiChatCacheVO(reply, steps));

        emitSse(emitter, "done", new AiChatResultVO(sessionId, reply, steps));
        emitter.complete();
    }

    @Override
    public List<AiChatMessage> getHistory(String sessionId) {
        if (!StringUtils.hasText(sessionId)) {//StringUtils.hasText(sessionId)判断sessionId为空
            return Collections.emptyList();//Collections.emptyList();一个固定的空列表
        }
        Long userId = StpUtil.getLoginIdAsLong();
        return readHistory(KEY_PREFIX + accessFor(userId).scope() + ":" + sessionId);//readHistory 根据传进去的 key（前缀+用户id+会话id），去 Redis / 文件里取出保存好的聊天记录，包装成 List<AiChatMessage> 返回。
    }

    private JsonNode callDeepSeek(List<Map<String, Object>> messages, AiAccess access) throws Exception {
        boolean withTools = access != null;
        try {
            String url = aiProperties.getBaseUrl() + "/chat/completions";

            Map<String, Object> body = new HashMap<>();
            body.put("model", aiProperties.getModel());
            body.put("messages", messages);
            if (withTools) {
                List<Map<String, Object>> schemas = aiToolExecutor.getToolSchemas(access);
                if (!schemas.isEmpty()) {
                    body.put("tools", schemas);
                    body.put("tool_choice", "auto");
                }
            }

            String json = objectMapper.writeValueAsString(body);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBearerAuth(aiProperties.getApiKey());
            HttpEntity<String> request = new HttpEntity<>(json, headers);

            RestTemplate restTemplate = newDeepSeekRestTemplate();
            logRequestHeaders(url, headers);
            ResponseEntity<String> response = restTemplate.exchange(
                    url,
                    HttpMethod.POST,
                    request,
                    String.class
            );

            String rawBody = response.getBody();
            log.info("DeepSeek response: status={}, rawBody={}",
                    response.getStatusCodeValue(), rawBody);

            if (!response.getStatusCode().is2xxSuccessful()) {
                throw new DeepSeekApiException(response.getStatusCodeValue(),
                        errorMessageFromRawBody(rawBody));
            }
            if (rawBody == null) {
                throw new DeepSeekApiException(response.getStatusCodeValue(),
                        "DeepSeek 返回空响应");
            }

            JsonNode root;
            try {
                root = objectMapper.readTree(rawBody);
            } catch (Exception parseException) {
                throw new DeepSeekApiException(response.getStatusCodeValue(),
                        "DeepSeek 响应不是 JSON: " + rawBody);
            }

            JsonNode choices = root.path("choices");
            if (!choices.isArray() || choices.size() == 0) {
                throw new DeepSeekApiException(response.getStatusCodeValue(),
                        "DeepSeek 返回缺少 choices: " + errorMessageFromRawBody(rawBody));
            }
            return choices.get(0).path("message");
        } catch (DeepSeekApiException e) {
            log.error("DeepSeek API error: status={}, message={}", e.getStatusCode(), e.getMessage());
            if (withTools && e.getStatusCode() != 401 && e.getStatusCode() != 403) {
                log.warn("工具调用请求失败，降级为无工具请求重试");
                return callDeepSeek(messages, null);
            }
            throw e;
        } catch (Exception e) {
            log.error("DeepSeek 请求失败: {}", e.getMessage(), e);
            if (withTools) {
                log.warn("工具调用请求异常，降级为无工具请求重试");
                return callDeepSeek(messages, null);
            }
            throw e;
        }
    }

    private String streamFinalAnswer(List<Map<String, Object>> messages, SseEmitter emitter,
                                     AtomicBoolean cancelled) throws Exception {
        String url = aiProperties.getBaseUrl() + "/chat/completions";

        Map<String, Object> body = new HashMap<>();
        body.put("model", aiProperties.getModel());
        body.put("messages", messages);
        body.put("stream", true);

        String json = objectMapper.writeValueAsString(body);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(aiProperties.getApiKey());
        logRequestHeaders(url, headers);

        StringBuilder answer = new StringBuilder();
        List<String> unparsedLines = new ArrayList<>();
        RestTemplate restTemplate = newDeepSeekRestTemplate();

        restTemplate.execute(url, HttpMethod.POST, httpRequest -> {
            httpRequest.getHeaders().putAll(headers);
            httpRequest.getBody().write(json.getBytes(StandardCharsets.UTF_8));
        }, response -> {
            int statusCode = response.getStatusCode().value();
            if (!response.getStatusCode().is2xxSuccessful()) {
                String rawBody = readResponseBody(response.getBody());
                log.error("DeepSeek stream response: status={}, rawBody={}", statusCode, rawBody);
                throw new DeepSeekApiException(statusCode, errorMessageFromRawBody(rawBody));
            }

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(response.getBody(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null && !cancelled.get()) {
                    if (!line.startsWith("data:")) {
                        continue;
                    }
                    String data = line.substring(5).trim();
                    if ("[DONE]".equals(data)) {
                        break;
                    }

                    JsonNode root;
                    try {
                        root = objectMapper.readTree(data);
                    } catch (Exception parseException) {
                        log.warn("DeepSeek 流式数据解析失败: {}", data);
                        unparsedLines.add(data);
                        break;
                    }

                    JsonNode error = root.path("error");
                    if (error.isObject()) {
                        throw new DeepSeekApiException(statusCode,
                                error.path("message").asText(error.toString()));
                    }

                    JsonNode choices = root.path("choices");
                    if (choices.isArray() && choices.size() > 0) {
                        JsonNode delta = choices.get(0).path("delta").path("content");
                        if (delta.isTextual()) {
                            String text = delta.asText();
                            if (!text.isEmpty()) {
                                answer.append(text);
                                emitSse(emitter, "delta", text);
                            }
                        }
                    }
                }
            }

            if (!unparsedLines.isEmpty()) {
                throw new DeepSeekApiException(statusCode,
                        "DeepSeek 返回了无法解析的数据: " + String.join("; ", unparsedLines));
            }
            return null;
        });

        return answer.toString();
    }
                 //发送sse
    private void emitSse(SseEmitter emitter, String type, Object data) {
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("type", type);
            payload.put("data", data);
            emitter.send(SseEmitter.event()//SseEmitter.event()创建一次sse事件
                    .name(type)//设置这条事件的event字段
                    .data(objectMapper.writeValueAsString(payload), MediaType.APPLICATION_JSON));//objectMapper.writeValueAsString(payload)转变为json字段
                                                                                                 //MediaType.APPLICATION_JSON告诉 Spring 这个 data 的媒体类型是 JSON
        } catch (Exception e) {
            throw new RuntimeException("SSE 发送失败", e);
        }//将业务数据统一包装成 {type, data} 结构，序列化为 JSON 后通过 SseEmitter 推送给客户端，构成一条完整的 SSE 事件。
    }
                     //带超时限制去执行工具
    private String executeToolWithTimeout(String toolName, String arguments, AiAccess access) {//arguments工具参数
        try {
            Future<String> future = toolExecutor.submit(() -> aiToolExecutor.execute(toolName, arguments, access));//`toolExecutor`：线程池对象，用来跑异步任务 `submit()`：提交一个任务给线程池，不用等它跑完，立刻返回`Future` 后面就是要执行的任务
            return future.get(TOOL_TIMEOUT_SECONDS, TimeUnit.SECONDS);//future.get()：阻塞等待刚才异步任务的返回结果 TOOL_TIMEOUT_SECONDS：最长等待多少秒（常量）  TimeUnit.SECONDS：单位是秒
        } catch (TimeoutException e) {//`TimeoutException`：专门超时，工具跑太久没出结果。
            return "{\"error\":\"工具执行超时\"}";
        } catch (Exception e) {//普通 `Exception`：其他所有异常，比如参数错、找不到工具、代码报错
            return "{\"error\":\"工具执行失败\"}";
        }
    }

    @PreDestroy
    public void shutdownToolExecutor() {
        toolExecutor.shutdownNow();
    }

    private RestTemplate newDeepSeekRestTemplate() {
        RestTemplate restTemplate = new RestTemplate();
        restTemplate.setErrorHandler(new ResponseErrorHandler() {
            @Override
            public boolean hasError(ClientHttpResponse response) {
                return false;
            }

            @Override
            public void handleError(ClientHttpResponse response) throws IOException {
                // 4xx/5xx 不自动抛异常，由调用方读取原始响应并处理
            }
        });
        SimpleClientHttpRequestFactory factory = new DeepSeekRequestFactory();
        factory.setConnectTimeout(10_000);
        factory.setReadTimeout(120_000);
        // 关闭 HttpURLConnection 输出流 streaming，否则 401 会先抛 HttpRetryException，读不到原始响应
        factory.setOutputStreaming(false);
        restTemplate.setRequestFactory(factory);
        return restTemplate;
    }

    private void logRequestHeaders(String url, HttpHeaders headers) {
        StringBuilder builder = new StringBuilder();
        headers.forEach((name, values) -> {
            if (builder.length() > 0) {
                builder.append(", ");
            }
            builder.append(name).append("=").append(maskHeaderValue(name, values));
        });
        log.info("DeepSeek request: url={}, headers=[{}]", url, builder);
    }

    private String maskHeaderValue(String name, List<String> values) {
        String value = String.join(";", values);
        if ("authorization".equalsIgnoreCase(name)) {
            if (value == null || value.length() < 12) {
                return "<redacted/auth-too-short>";
            }
            return value.substring(0, 6) + "****(len=" + value.length() + ")";
        }
        return value;
    }

    private String errorMessageFromRawBody(String rawBody) {
        if (!StringUtils.hasText(rawBody)) {
            return "DeepSeek 返回空响应";
        }
        try {
            JsonNode root = objectMapper.readTree(rawBody);
            String message = root.path("error").path("message").asText("");
            if (StringUtils.hasText(message)) {
                return message;
            }
            if (root.path("error").isObject()) {
                return root.path("error").toString();
            }
        } catch (Exception ignored) {
            // 非 JSON 时返回原文
        }
        return rawBody;
    }

    private String readResponseBody(InputStream inputStream) {
        if (inputStream == null) {
            return "";
        }
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            StringBuilder body = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                body.append(line).append('\n');
            }
            return body.toString();
        } catch (IOException e) {
            log.warn("读取 DeepSeek 错误响应失败: {}", e.getMessage());
            return "";
        }
    }

    private void sendStreamError(SseEmitter emitter, Exception e) {
        String message = e instanceof DeepSeekApiException
                ? e.getMessage()
                : StringUtils.hasText(e.getMessage()) ? e.getMessage() : e.getClass().getSimpleName();
        try {
            emitSse(emitter, "error", message);
            emitter.complete();
        } catch (Exception sendError) {
            log.warn("发送 SSE 错误事件失败: {}", sendError.getMessage());
            try {
                emitter.completeWithError(sendError);
            } catch (Exception ignored) {
                // emitter 可能已断开
            }
        }
    }

    private static class DeepSeekApiException extends RuntimeException {
        private final int statusCode;

        DeepSeekApiException(int statusCode, String message) {
            super(message);
            this.statusCode = statusCode;
        }

        int getStatusCode() {
            return statusCode;
        }
    }

    private String buildCacheKey(String userId, String message) {
        String hash = DigestUtils.md5DigestAsHex(message.getBytes(StandardCharsets.UTF_8));
        return CACHE_PREFIX + userId + ":" + aiProperties.getModel() + ":" + hash;//用消息内容算出 MD5 指纹，拼接 `用户ID + 模型 + 指纹`，拼成 Redis 的 key
    }

    private AiChatCacheVO readCache(String cacheKey) {
        String json = stringRedisTemplate.opsForValue().get(cacheKey);
        if (!StringUtils.hasText(json)) {//有数据就返回false 所以没数据才执行
            return null;
        }
        try {
            return objectMapper.readValue(json, AiChatCacheVO.class);
        } catch (Exception e) {
            return null;
        }
    }

    private void writeCache(String cacheKey, AiChatCacheVO cache) {
        // 工具结果依赖实时业务数据，避免重复提问时读到旧统计。
        if (cache.getSteps() != null && !cache.getSteps().isEmpty()) return;
        try {
            stringRedisTemplate.opsForValue().set(
                    cacheKey,
                    objectMapper.writeValueAsString(cache),
                    CACHE_TTL
            );
        } catch (Exception e) {
            // 缓存失败不阻断 AI 回答
        }
    }

    private String summaryKey(String key) {
        return SUMMARY_PREFIX + key;
    }

    private String readSummary(String key) {
        String summary = stringRedisTemplate.opsForValue().get(key);
        return StringUtils.hasText(summary) ? summary : "";//有有效文字就返回原文，没有就返回空字符串，避免返回 null。
    }

    private void writeSummary(String key, String summary) {
        try {
            stringRedisTemplate.opsForValue().set(key, summary, EXPIRE_TIME);
        } catch (Exception e) {
            // 摘要写入失败不阻断对话
        }
    }

    //没超 6000 直接退出；已有摘要就裁剪历史并退出；没有摘要就组装对话请求大模型生成摘要，拿到有效摘要后保存摘要、裁剪历史存入 Redis，生成失败也不影响聊天。
    private void compactHistoryIfNeeded(Long userId, String sessionId, String key, List<AiChatMessage> history) {
        int totalChars = 0;
        for (AiChatMessage message : history) {//把 history 集合里面每一条 AiChatMessage 对象，依次拿出来赋值给变量 message，循环处理每一条消息。
            totalChars += message.getContent() == null ? 0 : message.getContent().length();
        }
        if (totalChars <= MAX_HISTORY_CHARS) {//MAX_HISTORY_CHARS常数6000
            return;
        }//统计对话全部文字总长度，没超过 6000 就直接结束；超过执行下面代码。

        String currentSummaryKey = summaryKey(key);//拼出存摘要的 Redis 的 key。
         if (StringUtils.hasText(readSummary(currentSummaryKey))) {//调用readSummary 去 Redis 拿这个会话的摘要，然后判断摘要是不是真的有内容 true的话就执行
            writeHistory(key, tail(history, KEEP_RECENT_AFTER_COMPACT));//-把聊天历史裁短，只保留最近几条，写回 Redis。
            return; //退出整个方法
        }

        List<Map<String, Object>> summaryMessages = new ArrayList<>();
        summaryMessages.add(messageMap("system",
                "请将以下仓库管理系统多轮对话压缩成简洁摘要，保留关键业务信息、用户需求和最终结论，不要编造数据。"));
        for (AiChatMessage message : history) {
            summaryMessages.add(messageMap(message.getRole(), message.getContent()));
        }//组装一份请求发给大模型，让 AI 把长长的对话浓缩成一段摘要。后续这个摘要会替代很早之前的聊天内容存到 Redis，减少传给大模型的文字量，省钱、提速，同时 AI 还能记住之前聊的业务。

        try {
            JsonNode node = callDeepSeek(summaryMessages, null);
            String summary = node.path("content").asText("").trim();
            if (StringUtils.hasText(summary)) {
                writeSummary(currentSummaryKey, summary);
                writeHistory(key, tail(history, KEEP_RECENT_AFTER_COMPACT));
            }//调用 DeepSeek 一次性拿到结果，提取摘要；摘要有效就把摘要存入 Redis，并裁剪会话历史再写回 Redis。
        } catch (Exception e) {
            // 压缩失败不阻断主流程
        }
    }

    private boolean hasToolCalls(JsonNode message) {//检查大模型是否下发了工具调用指令。
                                //JsonNode用来接收大模型返回的 JSON 结果，方便读取里面字段
        JsonNode toolCalls = message.path("tool_calls");//取出 JSON 里 `tool_calls` 这一块
        return toolCalls.isArray() && toolCalls.size() > 0;//`toolCalls.isArray()`：判断它是不是数组‘  `toolCalls.size() > 0`：数组里面要有内容
    }

    private Map<String, Object> messageMap(String role, String content) {//封装消息，统一格式，防 null，复用。
        Map<String, Object> message = new HashMap<>();
        message.put("role", role);
        message.put("content", content == null ? "" : content);
        return message;
    }

    private Map<String, Object> assistantToolCallMessage(List<Map<String, Object>> toolCalls) {//生成一条 “AI 发起工具调用” 的消息
        Map<String, Object> message = new HashMap<>();
        message.put("role", "assistant");
        message.put("content", "");
        message.put("tool_calls", toolCalls);
        return message;
    }

    private Map<String, Object> toolResultMessage(String callId, String content) {
        Map<String, Object> message = new HashMap<>();
        message.put("role", "tool");
        message.put("tool_call_id", callId);
        message.put("content", content);
        return message;
    }

    private boolean removeLastAssistant(List<AiChatMessage> history) {//点击重生成用的：检查对话历史，末尾是 AI 回复就删掉它，给大模型重新生成的机会；列表空或者最后一条是用户消息，则不删除。
        if (history.isEmpty()) {//`isEmpty()`：判断字符串内容是不是空。
            return false;
        }
        AiChatMessage last = history.get(history.size() - 1);
        if (!"assistant".equals(last.getRole())) {
            return false;
        }
        history.remove(history.size() - 1);
        return true;
    }

    private List<AiChatMessage> readHistory(String key) {
        String json = stringRedisTemplate.opsForValue().get(key);//去 Redis，按 key 取出保存好的历史聊天记录（json 字符串）。  • .opsForValue()：操作 Redis String 类型（普通键值对）

        if (!StringUtils.hasText(json)) {
            return new ArrayList<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<AiChatMessage>>() {//readValue 把json字符转为java对象  TypeReference<List<AiChatMessage>>：告诉它要转成 List<AiChatMessage> 聊天消息列表
            });
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private void writeHistory(String key, List<AiChatMessage> history) {
        try {
            stringRedisTemplate.opsForValue().set(//stringRedisTemplate.opsForValue().set(key, JSON文本)
                    key,
                    objectMapper.writeValueAsString(history),//Redis 只能存文字，存不了 Java 对象，必须转 JSON。
                    EXPIRE_TIME//一天1过期
            );
        } catch (Exception e) {
            // Redis 存储失败不阻断 AI 回答
        }
    }

    private List<AiChatMessage> tail(List<AiChatMessage> list, int maxSize) {//List<AiChatMessage> list很多条ai回答  maxSize能返回的最大数量
        if (list.size() <= maxSize) {
            return list;
        }                       //subList(x, y) 左闭右开区间：包含 `x`，不包含 `y`。
        return new ArrayList<>(list.subList(list.size() - maxSize, list.size()));
                                           //list.size()总共有多少条消息
                                           //list.size()‑maxSize起始下标
                                           //list.size()结束下标
    }
}
