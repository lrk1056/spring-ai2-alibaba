package com.lrk.security;

/**
 * 保存当前请求的登录用户信息，供 MCP 工具方法读取。
 */
public final class UserInfoHolder {

    // 使用 InheritableThreadLocal：当前请求线程创建的子线程也能拿到登录用户信息
    private static final InheritableThreadLocal<String> USER_INFO = new InheritableThreadLocal<>();

    private UserInfoHolder() {
    }

    public static void setUserInfo(String userInfo) {
        USER_INFO.set(userInfo);
    }

    public static String getUserInfo() {
        return USER_INFO.get();
    }

    public static void clear() {
        // 请求结束后必须移除，防止线程复用导致用户信息串号
        USER_INFO.remove();
    }
}
