package com.sky.service.impl;

import com.sky.dto.UserLoginDTO;
import com.sky.dto.UserRegisterDTO;
import com.sky.entity.SysRole;
import com.sky.entity.User;
import com.sky.exception.AccountAlreadyExistsException;
import com.sky.exception.BaseException;
import com.sky.exception.LoginFailedException;
import com.sky.mapper.SysRoleMapper;
import com.sky.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PhoneRegistrationTest {
    private static final String PHONE = "13800000000";
    private final UserMapper users = mock(UserMapper.class);
    private final UserServiceImpl service = new UserServiceImpl();
    private final UserRegisterDTO form = new UserRegisterDTO();

    @BeforeEach
    void setUp() {
        SysRoleMapper roles = mock(SysRoleMapper.class);
        SysRole role = new SysRole();
        role.setId(3L);
        when(roles.selectList(any())).thenReturn(Collections.singletonList(role));
        ReflectionTestUtils.setField(service, "userMapper", users);
        ReflectionTestUtils.setField(service, "sysRoleMapper", roles);
        when(users.insert(any(User.class))).thenAnswer(call -> {
            User user = call.getArgument(0);
            user.setId(22L);
            return 1;
        });
        form.setPhone(PHONE);
        form.setPassword("test-only");
        form.setConfirmPassword(form.getPassword());
    }

    @Test
    void registersAndLogsInByPhone() {
        User user = service.register(form);
        assertEquals("普通用户", user.getName());
        assertEquals(PHONE, user.getPhone());
        assertNull(user.getUsername());
        verify(users).insertUserRole(22L, 3L);
        when(users.listByPhone(PHONE)).thenReturn(Collections.singletonList(user));
        UserLoginDTO login = new UserLoginDTO();
        login.setPhone(PHONE);
        login.setPassword(form.getPassword());
        assertSame(user, service.login(login));
        login.setPassword("incorrect");
        assertThrows(LoginFailedException.class, () -> service.login(login));
    }

    @Test
    void rejectsInvalidOrUsedPhone() {
        form.setPhone(null);
        assertThrows(BaseException.class, () -> service.register(form));
        form.setPhone("123");
        assertThrows(BaseException.class, () -> service.register(form));
        form.setPhone(PHONE);
        when(users.listByPhone(PHONE)).thenReturn(Collections.singletonList(new User()));
        assertThrows(AccountAlreadyExistsException.class, () -> service.register(form));
        verify(users, never()).insert(any(User.class));
    }

    @Test
    void rejectsAmbiguousLogin() {
        when(users.listByPhone(PHONE)).thenReturn(Arrays.asList(new User(), new User()));
        UserLoginDTO login = new UserLoginDTO();
        login.setPhone(PHONE);
        login.setPassword(form.getPassword());
        assertThrows(LoginFailedException.class, () -> service.login(login));
    }
}
