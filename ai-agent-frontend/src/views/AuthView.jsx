import React, { useState } from 'react';
import { motion } from 'framer-motion';
import { Lock, User, ArrowRight, Loader2 } from 'lucide-react';
import { AUTH_BASE } from '../api/config';

export default function AuthView({ onLoginSuccess }) {
    const [isRegister, setIsRegister] = useState(false);
    const [username, setUsername] = useState('');
    const [password, setPassword] = useState('');
    const [loading, setLoading] = useState(false);

    const handleSubmit = async () => {
        if (!username || !password) return alert("请输入账号密码");
        setLoading(true);
        // auth 接口在 /api/v2
        const endpoint = isRegister ? '/register' : '/login';

        try {
            const res = await fetch(`${AUTH_BASE}${endpoint}`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ username, password })
            });
            const data = await res.json();

            if (res.ok) {
                localStorage.setItem('auth_token', data.token);
                localStorage.setItem('user_id', data.userId);
                localStorage.setItem('username', data.username);
                onLoginSuccess(data);
            } else {
                alert(data.message || "操作失败");
            }
        } catch (e) {
            alert("连接服务器失败，请确保后端已启动");
            console.error(e);
        } finally {
            setLoading(false);
        }
    };

    return (
        <div className="flex flex-col items-center justify-center min-h-[60vh]">
            <motion.div
                initial={{ opacity: 0, y: 20 }}
                animate={{ opacity: 1, y: 0 }}
                className="w-full max-w-md bg-white border border-gray-200 rounded-3xl p-8 shadow-lg"
            >
                <h2 className="text-3xl font-bold text-center mb-8 bg-clip-text text-transparent bg-gradient-to-r from-amber-500 to-yellow-500">
                    {isRegister ? '创建数字身份' : '连接神经元'}
                </h2>

                <div className="space-y-4">
                    <div className="relative">
                        <User className="absolute left-4 top-1/2 -translate-y-1/2 w-5 h-5 text-gray-400" />
                        <input
                            type="text"
                            placeholder="用户名"
                            className="w-full bg-gray-50 border border-gray-200 rounded-xl py-4 pl-12 pr-4 focus:border-amber-400 outline-none transition-colors text-gray-800"
                            value={username}
                            onChange={e => setUsername(e.target.value)}
                        />
                    </div>
                    <div className="relative">
                        <Lock className="absolute left-4 top-1/2 -translate-y-1/2 w-5 h-5 text-gray-400" />
                        <input
                            type="password"
                            placeholder="登录密码"
                            className="w-full bg-gray-50 border border-gray-200 rounded-xl py-4 pl-12 pr-4 focus:border-amber-400 outline-none transition-colors text-gray-800"
                            value={password}
                            onChange={e => setPassword(e.target.value)}
                            onKeyDown={e => e.key === 'Enter' && handleSubmit()}
                        />
                    </div>
                </div>

                <button
                    onClick={handleSubmit}
                    disabled={loading}
                    className="w-full mt-8 py-4 bg-amber-500 rounded-xl font-bold hover:bg-amber-400 transition-all flex items-center justify-center space-x-2 text-white"
                >
                    {loading ? <Loader2 className="w-5 h-5 animate-spin" /> : <span>{isRegister ? '立即注册' : '登 录'}</span>}
                    {!loading && <ArrowRight className="w-5 h-5" />}
                </button>

                <p className="text-center mt-6 text-gray-400 text-sm">
                    {isRegister ? '已有账号？' : '首次访问？'}
                    <button
                        onClick={() => setIsRegister(!isRegister)}
                        className="text-amber-500 hover:text-amber-600 ml-2 font-medium"
                    >
                        {isRegister ? '直接登录' : '注册新身份'}
                    </button>
                </p>
            </motion.div>
        </div>
    );
}
