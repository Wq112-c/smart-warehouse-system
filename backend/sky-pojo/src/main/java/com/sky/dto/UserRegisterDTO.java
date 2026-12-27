package com.sky.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class UserRegisterDTO implements Serializable {

    private String password;

    private String confirmPassword;

    private String phone;

}
