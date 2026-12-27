package com.sky.config;

import lombok.var;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.ReflectionUtils;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import java.util.List;

@Configuration
public class SwaggerFixConfig {

    @Bean
    public BeanPostProcessor springfoxHandlerProviderBeanPostProcessor() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
                if (bean instanceof RequestMappingHandlerMapping) {
                    fixHandlerMapping(bean);
                }
                return bean;
            }

            private void fixHandlerMapping(Object bean) {
                List<?> mappings;
                try {
                    var field = ReflectionUtils.findField(bean.getClass(), "handlerMappings");
                    field.setAccessible(true);
                    mappings = (List<?>) field.get(bean);
                    mappings.removeIf(m -> m.toString().contains("springfox"));
                } catch (Exception e) {
                    // 异常直接忽略，不阻断启动
                }
            }
        };
    }
}