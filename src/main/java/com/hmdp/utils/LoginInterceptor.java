package com.hmdp.utils;

import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

// 对于需要登录信息的进行拦截，
public class LoginInterceptor implements HandlerInterceptor {

    //拦截前，对用户信息校验
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 1.在ThreadLocal查看是否有用户信息
        // 没有，就拦截
        if (UserHolder.getUser() == null) {
            response.setStatus(401);
            return false;
        }

        // 有用户，放行
        return true;
    }
}
