package com.sky.dto;

import lombok.Data;
import java.util.List;

@Data
public class UserInfoDTO {
    private List<String> roles;
    private List<String> permissions;
    private String name;
    private String avatar;
    private String introduction;
}