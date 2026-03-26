// 后端 API 地址
// Auth 在 v2，核心业务 AgentController 在 v3
export const AUTH_BASE = "http://localhost:8080/api/v2/auth";
export const API_BASE = "http://localhost:8080/api/v3";

// 获取或生成用户ID (用于匿名场景，本系统主要依赖登录后的 userId)
export const getLocalUserId = () => {
    const STORAGE_KEY = 'app_user_id';
    let id = localStorage.getItem(STORAGE_KEY);
    if (!id) {
        id = "user_" + Math.random().toString(36).substr(2, 6);
        localStorage.setItem(STORAGE_KEY, id);
    }
    return id;
};