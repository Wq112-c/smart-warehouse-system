package com.sky.ai.tool;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sky.entity.UserOrders;
import com.sky.mapper.UserOrdersMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class QueryOrderStatisticsTool implements AiTool {

    @Autowired
    private UserOrdersMapper userOrdersMapper;

    @Autowired
    private ObjectMapper objectMapper;

    @Override
    public String getName() {
        return "query_order_statistics";
    }

    @Override
    public String getDescription() {
        return "查询订单数量和不同订单状态的统计信息";
    }

    @Override
    public Map<String, Object> getParametersSchema() {
        return new HashMap<>();
    }

    @Override
    public String permission() { return "userorder:query"; }

    @Override
    public String execute(String argumentsJson, AiAccess access) {
        try {
            long totalCount = userOrdersMapper.selectCount(scope(access));
            long todayCount = userOrdersMapper.selectCount(
                    scope(access)
                            .ge(UserOrders::getCreateTime, LocalDate.now().atStartOfDay())
            );

            List<Map<String, Object>> statusList = new ArrayList<>();
            String[] statusNames = {
                    "待付款", "已付款待入库", "审核驳回", "入库完成", "已取消", "出库完成"
            };
            for (int i = 0; i < statusNames.length; i++) {
                long count = userOrdersMapper.selectCount(
                        scope(access).eq(UserOrders::getStatus, i)
                );
                Map<String, Object> item = new HashMap<>();
                item.put("status", i);
                item.put("name", statusNames[i]);
                item.put("count", count);
                statusList.add(item);
            }

            Map<String, Object> result = new HashMap<>();
            result.put("scope", access.allows("order:listAll") ? "全部订单" : "本人订单");
            result.put("totalCount", totalCount);
            result.put("todayCount", todayCount);
            result.put("statusList", statusList);
            return objectMapper.writeValueAsString(result);
        } catch (Exception e) {
            return "{\"error\":\"查询订单统计失败\"}";
        }
    }

    private LambdaQueryWrapper<UserOrders> scope(AiAccess access) {
        return new LambdaQueryWrapper<UserOrders>()
                .eq(!access.allows("order:listAll"), UserOrders::getUserId, access.userId());
    }
}
