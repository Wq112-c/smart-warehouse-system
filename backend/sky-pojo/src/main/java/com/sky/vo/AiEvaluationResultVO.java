package com.sky.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AiEvaluationResultVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String caseName;//案例名字

    private String question;//问题

    private String expectedTool;//预期要调用的工具

    private Boolean passed;//是否通过

    private List<AiToolStepVO> steps;//步骤集合（工具调用步骤列表）

    private String reply;//ai返回的回答

}
