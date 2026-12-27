package com.sky.config;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class SaTokenWebConfig implements WebMvcConfigurer {

    //所有接口进来先检查有没有登录，只有 /user/login 这个登录接口不用检查，没登录就直接抛异常，交给全局异常返回失败信息。
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SaInterceptor(handle -> {
                    StpUtil.checkLogin();
                }).isAnnotation(true))
                .addPathPatterns("/**")

                .excludePathPatterns(
                        "/user/login",
                        "/user/register",
                        "/",
                        "/index.html",
                        "/css/**",
                        "/js/**",
                        "/favicon.ico");
    }
}
