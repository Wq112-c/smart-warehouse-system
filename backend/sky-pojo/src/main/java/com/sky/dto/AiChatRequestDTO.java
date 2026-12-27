package com.sky.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class AiChatRequestDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String sessionId;

    private String message;

    /** 是否重新生成当前问题的最新回答 */
    private Boolean regenerate;//重新生成

}
