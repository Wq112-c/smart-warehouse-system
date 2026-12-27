package com.sky.vo;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
public class UserProfileVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String username;

    private String name;

    private String phone;

    private String sex;

    private String consignee;

    private String address;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

}
