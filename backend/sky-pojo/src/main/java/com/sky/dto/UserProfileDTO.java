package com.sky.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class UserProfileDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String name;

    private String phone;

    private String sex;

    private String consignee;

    private String address;

}
