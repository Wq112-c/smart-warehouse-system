package com.sky.service.impl;


import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.sky.entity.UserOrderDetail;
import com.sky.mapper.UserOrderDetailMapper;
import com.sky.service.UserOrderDetailService;
import org.springframework.stereotype.Service;

@Service
public class UserOrderDetailServiceImpl
        extends ServiceImpl<UserOrderDetailMapper, UserOrderDetail>
        implements UserOrderDetailService {

}