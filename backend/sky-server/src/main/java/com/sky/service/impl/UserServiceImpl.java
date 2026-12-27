package com.sky.service.impl;


import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.sky.constant.MessageConstant;
import com.sky.constant.StatusConstant;
import com.sky.dto.UserInfoDTO;
import com.sky.dto.UserLoginDTO;
import com.sky.dto.UserProfileDTO;
import com.sky.dto.UserRegisterDTO;
import com.sky.entity.User;
import com.sky.entity.SysRole;
import com.sky.exception.AccountAlreadyExistsException;
import com.sky.exception.AccountLockedException;
import com.sky.exception.AccountNotFoundException;
import com.sky.exception.BaseException;
import com.sky.exception.LoginFailedException;
import com.sky.mapper.SysRoleMapper;
import com.sky.mapper.PermissionMapper;
import com.sky.service.UserService;
import com.sky.mapper.UserMapper;
import com.sky.vo.UserProfileVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.DigestUtils;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {
    @Autowired
    private UserMapper userMapper;

    @Autowired
    private SysRoleMapper sysRoleMapper;

    @Autowired
    private PermissionMapper permissionMapper;

    @Override
    public User login(UserLoginDTO userLoginDTO) {
        String phone = validatePhone(userLoginDTO.getPhone());
        String password = userLoginDTO.getPassword();
        if (!StringUtils.hasText(password)) {
            throw new LoginFailedException(MessageConstant.PASSWORD_NOT_EMPTY);
        }
        List<User> users = userMapper.listByPhone(phone);
        if (users.size() != 1) {
            throw new LoginFailedException("手机号或密码错误");
        }
        User user = users.get(0);
        if (!DigestUtils.md5DigestAsHex(password.getBytes()).equals(user.getPassword())) {
            throw new LoginFailedException("手机号或密码错误");
        }
        if (user.getStatus() == StatusConstant.DISABLE) {
            throw new AccountLockedException(MessageConstant.ACCOUNT_LOCKED);
        }
        return user;
    }

    private String validatePhone(String value) {
        if (!StringUtils.hasText(value)) {
            throw new BaseException(MessageConstant.PHONE_NOT_EMPTY);
        }
        String phone = value.trim();
        if (!phone.matches("^1[3-9]\\d{9}$")) {
            throw new BaseException(MessageConstant.PHONE_FORMAT_ERROR);
        }
        return phone;
    }

    private void checkPhoneAvailable(String phone, Long currentUserId) {
        for (User existing : userMapper.listByPhone(phone)) {
            if (currentUserId == null || !currentUserId.equals(existing.getId())) {
                throw new AccountAlreadyExistsException("手机号已被使用");
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public User register(UserRegisterDTO userRegisterDTO) {
        String phone = validatePhone(userRegisterDTO.getPhone());
        String password = userRegisterDTO.getPassword();
        String confirmPassword = userRegisterDTO.getConfirmPassword();

        if (!StringUtils.hasText(password)) {
            throw new LoginFailedException(MessageConstant.PASSWORD_NOT_EMPTY);
        }
        if (!password.equals(confirmPassword)) {
            throw new LoginFailedException(MessageConstant.PASSWORD_NOT_SAME);
        }
        checkPhoneAvailable(phone, null);

        User user = User.builder()
                .name("普通用户")
                .password(DigestUtils.md5DigestAsHex(password.getBytes()))
                .phone(phone)
                .status(StatusConstant.ENABLE)
                .createTime(LocalDateTime.now())
                .updateTime(LocalDateTime.now())
                .build();
        userMapper.insert(user);
        fillRegisterAudit(user.getId());
        bindDefaultRole(user.getId());
        return user;
    }

    private void fillRegisterAudit(Long userId) {
        User audit = new User();
        audit.setId(userId);
        audit.setCreateUser(userId);
        audit.setUpdateUser(userId);
        audit.setUpdateTime(LocalDateTime.now());
        userMapper.updateById(audit);
    }

    private void bindDefaultRole(Long userId) {
        List<SysRole> roles = sysRoleMapper.selectList(
                Wrappers.<SysRole>lambdaQuery().eq(SysRole::getRoleName, "普通用户")
        );
        if (!roles.isEmpty()) {
            userMapper.insertUserRole(userId, roles.get(0).getId());
        }
    }

    @Override
    public UserInfoDTO getUserInfo() {
        Long userId = StpUtil.getLoginIdAsLong();
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new AccountNotFoundException(MessageConstant.ACCOUNT_NOT_FOUND);
        }

        UserInfoDTO userInfo = new UserInfoDTO();
        userInfo.setName(user.getName() == null ? user.getUsername() : user.getName());
        userInfo.setAvatar("");
        userInfo.setIntroduction("");
        userInfo.setRoles(permissionMapper.listRolesByUserId(userId));
        userInfo.setPermissions(permissionMapper.listPermissionsByUserId(userId));
        return userInfo;
    }

    @Override
    public UserProfileVO getProfile() {
        Long userId = StpUtil.getLoginIdAsLong();
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new AccountNotFoundException(MessageConstant.ACCOUNT_NOT_FOUND);
        }
        return toProfileVO(user);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserProfileVO updateProfile(UserProfileDTO userProfileDTO) {
        String phone = validatePhone(userProfileDTO.getPhone());
        validateProfile(userProfileDTO);

        Long userId = StpUtil.getLoginIdAsLong();
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new AccountNotFoundException(MessageConstant.ACCOUNT_NOT_FOUND);
        }

        user.setName(userProfileDTO.getName().trim());
        checkPhoneAvailable(phone, userId);
        user.setPhone(phone);
        user.setSex(userProfileDTO.getSex());
        user.setConsignee(userProfileDTO.getConsignee().trim());
        user.setAddress(userProfileDTO.getAddress().trim());
        user.setUpdateTime(LocalDateTime.now());
        user.setUpdateUser(userId);
        if (user.getCreateUser() == null) {
            user.setCreateUser(userId);
        }
        userMapper.updateById(user);
        return toProfileVO(user);
    }

    private void validateProfile(UserProfileDTO dto) {
        if (!StringUtils.hasText(dto.getName())) {
            throw new BaseException(MessageConstant.NAME_NOT_EMPTY);
        }
        if (!StringUtils.hasText(dto.getSex())) {
            throw new BaseException(MessageConstant.SEX_NOT_EMPTY);
        }
        if (!"男".equals(dto.getSex()) && !"女".equals(dto.getSex())) {
            throw new BaseException(MessageConstant.SEX_NOT_VALID);
        }
        if (!StringUtils.hasText(dto.getConsignee())) {
            throw new BaseException(MessageConstant.CONSIGNEE_NOT_EMPTY);
        }
        if (!StringUtils.hasText(dto.getAddress())) {
            throw new BaseException(MessageConstant.ADDRESS_NOT_EMPTY);
        }
    }

    private UserProfileVO toProfileVO(User user) {
        UserProfileVO vo = new UserProfileVO();
        BeanUtils.copyProperties(user, vo);
        return vo;
    }
}
