package com.sky.service;

import com.sky.dto.AiChatRequestDTO;
import com.sky.vo.AiChatResultVO;
import com.sky.vo.AiEvaluationResultVO;
import com.sky.vo.AiToolStepVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Service
public class AiEvaluationService {

    private static final List<AiTestCase> TEST_CASES = Arrays.asList(
            new AiTestCase("库存预警", "哪些物料需要补货？", "query_stock_warning"),
            new AiTestCase("物料查询", "查一下防滑手套", "query_material"),
            new AiTestCase("订单统计", "订单统计如何？", "query_order_statistics")
    );

    @Autowired
    private AiChatService aiChatService;

    public List<AiEvaluationResultVO> run() throws Exception {
        List<AiEvaluationResultVO> results = new ArrayList<>();
        for (AiTestCase testCase : TEST_CASES) {
            AiChatRequestDTO request = new AiChatRequestDTO();
            request.setMessage(testCase.getQuestion());

            AiChatResultVO result = aiChatService.chat(request);
            boolean passed = false;
            for (AiToolStepVO step : result.getSteps()) {//: → 遍历，依次取出集合里的每一个元素   整体把 steps 列表里每一条工具调用记录，挨个拿出来，临时叫 step，进入循环里面执行。
                if (testCase.getExpectedTool().equals(step.getToolName())) {//.equals对比俩数据一不一样
                    passed = true;
                    break;
                }
            }

            results.add(new AiEvaluationResultVO(
                    testCase.getCaseName(),
                    testCase.getQuestion(),
                    testCase.getExpectedTool(),
                    passed,
                    result.getSteps(),
                    result.getReply()
            ));
        }
        return results;
    }

    private static class AiTestCase {

        private final String caseName;
        private final String question;
        private final String expectedTool;

        private AiTestCase(String caseName, String question, String expectedTool) {
            this.caseName = caseName;
            this.question = question;
            this.expectedTool = expectedTool;
        }

        public String getCaseName() {
            return caseName;
        }

        public String getQuestion() {
            return question;
        }

        public String getExpectedTool() {
            return expectedTool;
        }
    }
}
