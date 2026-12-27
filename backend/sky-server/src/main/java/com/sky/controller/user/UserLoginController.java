package com.sky.controller.user;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.sky.dto.UserInfoDTO;
import com.sky.dto.UserRegisterDTO;
import com.sky.dto.UserLoginDTO;
import com.sky.entity.User;
import com.sky.result.Result;
import com.sky.service.UserService;
import com.sky.vo.UserLoginVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@Slf4j
@RequestMapping("/user")
public class UserLoginController {
    @Autowired
    private UserService userService;
    /**
     * 登录
     *
     * @param userLoginDTO
     * @return
     */
    @PostMapping("/login")
    public Result<UserLoginVO> login(@RequestBody UserLoginDTO userLoginDTO) {
//        log.info("用户登录：{}", userLoginDTO);

        User user = userService.login(userLoginDTO);

        // Sa-Token登录：把用户id传给Sa-Token
        StpUtil.login(user.getId());
        // Sa-Token自动生成token
        String token = StpUtil.getTokenValue();

        UserLoginVO userLoginVO = UserLoginVO.builder()//使用Lombok建造者模式创建VO对象。VO专门用来返回数据给前端。
                .id(user.getId())
                .userName(user.getUsername())
                .name(user.getName())
                .token(token)
                .build();
        return Result.success(userLoginVO);
    }

    /**
     * 注册
     */
    @PostMapping("/register")
    public Result<Void> register(@RequestBody UserRegisterDTO userRegisterDTO) {
        userService.register(userRegisterDTO);
        return Result.success();
    }

    /**
     * 退出登录
     */
    @PostMapping("/logout")
    @SaCheckPermission("user:profile")
    public Result<Void> logout() {
        StpUtil.logout();
        return Result.success();
    }

    @GetMapping("/info")
    @SaCheckPermission("user:profile")
    public Result<UserInfoDTO> getInfo() {
        UserInfoDTO userInfo = userService.getUserInfo();
        return Result.success(userInfo);
    }

}
