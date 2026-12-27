package com.sky.controller.ai;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sky.ai.ratelimit.AiRateLimiter;
import com.sky.ai.stream.AiStreamRegistry;
import com.sky.dto.AiChatMessage;
import com.sky.dto.AiChatRequestDTO;
import com.sky.entity.AiChatLog;
import com.sky.exception.AiRateLimitException;
import com.sky.result.Result;
import com.sky.service.AiChatLogService;
import com.sky.service.AiChatService;
import com.sky.service.AiEvaluationService;
import com.sky.vo.AiEvaluationResultVO;
import com.sky.vo.AiChatResultVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

@RestController
@RequestMapping("/ai")
public class AiChatController {

    private static final Logger log = LoggerFactory.getLogger(AiChatController.class);

    @Autowired
    private AiChatService aiChatService;

    @Autowired
    private AiChatLogService aiChatLogService;

    @Autowired
    private AiEvaluationService aiEvaluationService;

    @Autowired
    private AiRateLimiter aiRateLimiter;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AiStreamRegistry aiStreamRegistry;

    @PostMapping("/chat")
    @SaCheckPermission("ai:chat")//普通AI聊天接口，校验权限、限流，返回完整的AI回答结果。
    public Result<AiChatResultVO> chat(@RequestBody AiChatRequestDTO request) throws Exception {
        Long userId = StpUtil.getLoginIdAsLong();
        aiRateLimiter.checkLimit(userId, "chat");//aiRateLimiter = AI限流器检查这个用户，在 chat 这个接口（方法）下有没有触发频率限制（防止狂刷AI接口）；超限流会抛异常。
        return Result.success(aiChatService.chat(request));
    }

    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)//produces = MediaType.TEXT_EVENT_STREAM_VALUE   SSE流式接口，告诉前端：这个接口是持续不断推送文本流（打字机效果）。
    // 【1】主线程开始，从上往下执行
    @SaCheckPermission("ai:chat")//流式聊天接口，校验权限、限流，开启SSE长连接，逐字推送AI回复给前端。
    public SseEmitter chatStream(@RequestBody AiChatRequestDTO request) { //Spring 自带的类  用来让后端在接口返回之后，还能继续源源不断给前端发消息，实现SSE长推送。

        // （1）先执行
        Long userId = StpUtil.getLoginIdAsLong();

        // （2）再执行
        try {
            aiRateLimiter.checkLimit(userId, "chat_stream");
        } catch (AiRateLimitException e) {
            return errorEmitter(e.getMessage());
        }

        //（3） 再执行：创建管道、停止标记
        SseEmitter emitter = new SseEmitter(60000L);//创建SSE推送器，超时时间60000毫秒 = 60秒，60秒没传输完连接自动断开。
        AtomicBoolean cancelled = new AtomicBoolean(false);//线程安全标记，记录这个流式连接是否已经取消/关闭
        emitter.onCompletion(() -> cancelled.set(true));// 正常结束
        emitter.onTimeout(() -> cancelled.set(true));// 超时断开
        emitter.onError(error -> cancelled.set(true));// 出错断开  不管是正常结束、超时、报错，都把 cancelled 标记设为true，告诉后面AI线程：不要再继续推送文字了。


        // （4） 重点来了！这一行：只是【提交任务】，不会等里面代码跑完！
        CompletableFuture.runAsync(() -> {//新开一个异步子线程去跑AI生成逻辑。
            try {
                aiChatService.chatStream(request, emitter, userId, cancelled);
            } catch (Exception e) {
                log.error("AI 流式接口异常", e);
                sendSseError(emitter, e);
            }
        });
        // 👉 runAsync 就像：把纸条丢进任务筐，告诉线程池：有空帮我跑这段
        // 👉 主线程不会停在这里等！主线程继续往下！


        // （5） 主线程立刻执行这一句！！✅ 到这里：【主线程全部执行完毕，主线程结束释放】
        return emitter;
    }

    @GetMapping("/chat/history")
    @SaCheckPermission("ai:chat")//前端用 GET 带 sessionId 访问 /chat/history，加载对应会话聊天历史。
    public Result<List<AiChatMessage>> history(@RequestParam("sessionId") String sessionId) {
        return Result.success(aiChatService.getHistory(sessionId));
    }

    @GetMapping("/logs")
    @SaCheckPermission("ai:chat")//传sessionId查该会话全部日志，不传就查该用户最新100条日志
    public Result<List<AiChatLog>> logs(@RequestParam(value = "sessionId", required = false) String sessionId) {//1.这个参数是非必填，可以不传送 2.前端参数名字是 sessionId
        Long userId = StpUtil.getLoginIdAsLong();
        if (StringUtils.hasText(sessionId)) {
            return Result.success(aiChatLogService.listBySession(userId, sessionId));
        }
        return Result.success(aiChatLogService.listByUser(userId));
    }

    @PostMapping("/evaluate")
    @SaCheckPermission("ai:evaluate")//有权限校验，先限流，再自动跑评测用例返回评测结果。
    public Result<List<AiEvaluationResultVO>> evaluate() throws Exception {
        Long userId = StpUtil.getLoginIdAsLong();
        aiRateLimiter.checkLimit(userId, "evaluate");//aiRateLimiter.checkLimit是工具类里的方法，作用是检查用户有没有超过请求配额
                                                            //‘evaluate" 就是一个标识字符串：传到 checkLimit 里面，只用来写日志，记录是评测接口触发的限流。

        return Result.success(aiEvaluationService.run());
    }

    @PostMapping("/chat/stop")
    @SaCheckPermission("ai:chat")//校验权限，拿到登录用户，调用方法停止该会话的流式AI推送，返回成功。
    public Result<Void> stopGeneration(@RequestParam("sessionId") String sessionId) {
        Long userId = StpUtil.getLoginIdAsLong();
        aiStreamRegistry.stop(userId, sessionId);
        return Result.success();
    }

    private SseEmitter errorEmitter(String message) {//私有方法 作用：生成一条 SSE 长连接，给前端推送错误提示。
        SseEmitter emitter = new SseEmitter(60000L);//新建 SSE 长连接，超时时间 60000 毫秒 = 60 秒。
        sendSseError(emitter, message);
        return emitter;
    }

    private void sendSseError(SseEmitter emitter, Exception e) {
        String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        sendSseError(emitter, message);
    }

    private void sendSseError(SseEmitter emitter, String message) {
        try {
            Map<String, Object> payload = new HashMap<>();// new HashMap<>();新建一个空map
            payload.put("type", "error");//存一组：键 type，值 error
            payload.put("data", message);//再存一组：键 data，值是传进来的错误信息
            emitter.send(SseEmitter.event()//send()：把你组装好的 SSE 事件消息，通过这条长连接推送给前端。  SseEmitter.event()：创建一条 SSE 事件
                    .name("error")///设置这个事件名字为error
                    .data(objectMapper.writeValueAsString(payload), MediaType.APPLICATION_JSON));//objectMapper.writeValueAsString(payload)：把前面那个存放错误信息的 Map，转成 JSON 字符串   MediaType.APPLICATION_JSON：把 JSON 作为事件内容，告诉前端这是 JSON 格式
            emitter.complete();//关闭sse链接
        } catch (Exception e) {
            emitter.completeWithError(e);
        }
    }
}
