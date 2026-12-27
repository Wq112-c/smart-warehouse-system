package com.sky.controller.user;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.sky.dto.UserProfileDTO;
import com.sky.result.Result;
import com.sky.service.UserService;
import com.sky.vo.UserProfileVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/user/profile")
public class UserProfileController {

    @Autowired
    private UserService userService;

    @GetMapping
    @SaCheckPermission("user:profile")
    public Result<UserProfileVO> getProfile() {
        return Result.success(userService.getProfile());
    }

    @PutMapping
    @SaCheckPermission("user:profile")
    public Result<UserProfileVO> updateProfile(@RequestBody UserProfileDTO userProfileDTO) {
        return Result.success(userService.updateProfile(userProfileDTO));
    }

}
