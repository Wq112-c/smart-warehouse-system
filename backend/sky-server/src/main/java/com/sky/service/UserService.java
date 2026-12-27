package com.sky.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.sky.dto.UserInfoDTO;
import com.sky.dto.UserLoginDTO;
import com.sky.dto.UserProfileDTO;
import com.sky.dto.UserRegisterDTO;
import com.sky.entity.User;
import com.sky.vo.UserProfileVO;

public interface UserService extends IService<User> {
  User login(UserLoginDTO userLoginDTO);

  User register(UserRegisterDTO userRegisterDTO);

  UserInfoDTO getUserInfo();

  UserProfileVO getProfile();

  UserProfileVO updateProfile(UserProfileDTO userProfileDTO);
}
