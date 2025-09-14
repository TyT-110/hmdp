package com.hmdp.utils;

import com.hmdp.dto.UserDTO;
import com.hmdp.entity.User;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

public class LoginInterceptor implements HandlerInterceptor {

    //拦截前，对用户信息校验
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        //1.获取sessions
        HttpSession session = request.getSession();

        // 2.获取session当中的用户
        Object user = session.getAttribute("user");

        // 3. 判断是否存在
        if (user == null) {
            response.setStatus(401);
            // 4.不存在，拦截
            return false;
        }

        // 5.存在，用户信息保存在threadLocal里面
        UserHolder.saveUser((UserDTO) user);

        // 6.放行
        return true;
    }

    //拦截最后，销毁用户信息
    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) throws Exception {
        UserHolder.removeUser();
    }
}
