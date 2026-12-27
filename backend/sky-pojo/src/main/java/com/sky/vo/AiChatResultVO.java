package com.sky.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AiChatResultVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String sessionId;//会话id

    private String reply;//回答

    private List<AiToolStepVO> steps;//步骤列表

}
