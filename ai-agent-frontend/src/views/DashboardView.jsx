import React, { useEffect, useState } from 'react';
import { motion } from 'framer-motion';
import { History, ShoppingBag, Youtube, Clock, ExternalLink, RefreshCw, Search, CheckCircle2, RotateCw, BookOpen } from 'lucide-react';
import { API_BASE } from '../api/config';

export default function DashboardView({
                                          currentUserProfileId,
                                          onGoToQuiz,
                                          onGoToRecommend,
                                          onViewProfile,
                                          onSwitchProfile,
                                          onViewSearch,
                                          onClearUnread,
                                          historyVersion
                                      }) {
    const [candidates, setCandidates] = useState([]);
    const [searches, setSearches] = useState([]);
    const [activeTab, setActiveTab] = useState('search');
    const [isLoading, setIsLoading] = useState(true);

    const userId = localStorage.getItem('user_id');
    const token = localStorage.getItem('auth_token');

    // 初始化加载数据
    useEffect(() => {
        if (!userId || !token) return;
        const headers = { 'Authorization': `Bearer ${token}` };

        setIsLoading(true);
        Promise.all([
            fetch(`${API_BASE}/profile/history?userId=${userId}`, { headers }).then(res => res.json()),
            fetch(`${API_BASE}/user/history?userId=${userId}`, { headers }).then(res => res.json())
        ]).then(([candidateData, searchData]) => {
            const sortedCandidates = (candidateData || []).sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt));
            setCandidates(sortedCandidates);
            setSearches(searchData || []);
        }).catch(e => console.error(e))
            .finally(() => setIsLoading(false));
    }, [userId, token, historyVersion]);

    // 切换到搜索 Tab 时，标记已读
    useEffect(() => {
        if (activeTab === 'search') {
            const markRead = async () => {
                const headers = { 'Authorization': `Bearer ${token}` };
                try {
                    // 1. 发送请求给后端
                    await fetch(`${API_BASE}/user/mark-read?userId=${userId}`, { method: 'POST', headers });

                    // 2. 立即更新本地数据的状态，让列表红点瞬间消失
                    setSearches(prev => prev.map(s => ({ ...s, hasRead: true })));

                    // 3. 清除全局红点 (头像)
                    if (onClearUnread) onClearUnread();

                } catch (e) { console.error("Mark read failed", e); }
            };
            markRead();
        }
    }, [activeTab, userId, token, onClearUnread]);

    const activeProfile = candidates.find(c => c.id === currentUserProfileId) || candidates.find(c => c.hasSelected);

    const getTypeIcon = (type) => {
        if (type === 'COMMODITY') return <ShoppingBag className="w-4 h-4 text-orange-500" />;
        if (type === 'VIDEO') return <Youtube className="w-4 h-4 text-red-400" />;
        if (type === 'KNOWLEDGE') return <BookOpen className="w-4 h-4 text-blue-500" />;
        return <Search className="w-4 h-4" />;
    };

    return (
        <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} className="space-y-8">
            <div className="flex flex-col md:flex-row justify-between items-center gap-4">
                <h2 className="text-2xl font-bold flex items-center gap-2 text-gray-800">
                    <History className="text-amber-500" /> 个人数字档案
                </h2>
                <div className="flex gap-3">
                    <button onClick={onGoToQuiz} className="px-4 py-2 bg-gray-100 hover:bg-gray-200 rounded-lg text-sm transition-colors flex items-center gap-2 text-gray-700 border border-gray-200">
                        <RefreshCw className="w-4 h-4" />
                        <span>{activeProfile ? "迭代画像 (重新评测)" : "立即开启评测"}</span>
                    </button>
                    {activeProfile && (
                        <button onClick={onGoToRecommend} className="px-4 py-2 bg-amber-500 hover:bg-amber-400 text-white font-bold rounded-lg text-sm transition-colors flex items-center gap-2">
                            <ShoppingBag className="w-4 h-4" /><span>前往推荐中心</span>
                        </button>
                    )}
                </div>
            </div>

            {isLoading ? (
                <div className="py-20 text-center text-gray-400 animate-pulse">正在同步云端数据...</div>
            ) : !activeProfile && candidates.length === 0 ? (
                <div className="bg-white border-2 border-dashed border-gray-200 rounded-3xl p-12 text-center space-y-4">
                    <p className="text-gray-400 max-w-md mx-auto">您还没有建立个人画像。</p>
                </div>
            ) : (
                <>
                    <div className="flex bg-gray-100 rounded-xl p-1 w-fit border border-gray-200">
                        <button onClick={() => setActiveTab('search')} className={`px-6 py-2 rounded-lg text-sm font-medium transition-colors ${activeTab === 'search' ? 'bg-amber-500 text-white shadow-lg' : 'text-gray-500 hover:text-gray-800'}`}>推荐历史</button>
                        <button onClick={() => setActiveTab('profile')} className={`px-6 py-2 rounded-lg text-sm font-medium transition-colors ${activeTab === 'profile' ? 'bg-amber-500 text-white shadow-lg' : 'text-gray-500 hover:text-gray-800'}`}>画像记录</button>
                    </div>

                    <div className="grid gap-4">
                        {activeTab === 'profile' ? (
                            candidates.map((c, i) => {
                                const isActive = currentUserProfileId ? c.id === currentUserProfileId : c.hasSelected;
                                return (
                                    <div
                                        key={i}
                                        onClick={() => onViewProfile(c)}
                                        className={`bg-white border rounded-2xl p-6 transition-all group relative overflow-hidden cursor-pointer shadow-sm
                                            ${isActive ? 'border-amber-400 bg-amber-50/50' : 'border-gray-200 hover:border-gray-300 hover:bg-gray-50'}`}
                                    >
                                        <div className="flex justify-between mb-3 relative z-10">
                                            <div className="flex items-center gap-2">
                                                <span className="text-gray-500 font-mono text-xs border border-gray-200 px-2 py-0.5 rounded">Round {c.round}</span>
                                                <span className={`text-xs px-2 py-0.5 rounded font-bold ${c.modelType === 'A' ? 'text-orange-600 bg-orange-50' : 'text-amber-600 bg-amber-50'}`}>
                                                    Model {c.modelType}
                                                </span>
                                            </div>
                                            {isActive ? (
                                                <span className="flex items-center gap-1 text-xs text-amber-600 font-medium bg-amber-50 px-2 py-1 rounded border border-amber-200">
                                                    <CheckCircle2 className="w-3 h-3" /> 当前使用
                                                </span>
                                            ) : (
                                                <button
                                                    onClick={(e) => { e.stopPropagation(); onSwitchProfile(c.id); }}
                                                    className="flex items-center gap-1 text-xs text-gray-500 hover:text-gray-800 font-medium bg-gray-100 hover:bg-gray-200 px-2 py-1 rounded border border-gray-200 transition-colors"
                                                >
                                                    <RotateCw className="w-3 h-3" /> 切换至此
                                                </button>
                                            )}
                                        </div>
                                        <p className="text-gray-600 line-clamp-2 relative z-10 group-hover:text-gray-800 transition-colors">{c.summary}</p>
                                        <div className="mt-3 text-xs text-gray-400 font-mono relative z-10 flex justify-between">
                                            <span>{c.createdAt?.replace('T', ' ').split('.')[0]}</span>
                                            <span className="text-amber-500/0 group-hover:text-amber-500 transition-colors text-[10px] uppercase font-bold tracking-wider">Click details</span>
                                        </div>
                                    </div>
                                );
                            })
                        ) : (
                            searches.map((s, i) => (
                                <div key={i} onClick={() => onViewSearch(s)} className="bg-white border border-gray-200 rounded-2xl p-6 hover:bg-gray-50 transition-colors cursor-pointer group relative shadow-sm">
                                    {!s.hasRead && <div className="absolute top-4 right-4 w-2 h-2 bg-red-500 rounded-full animate-pulse shadow-[0_0_10px_red]" />}

                                    <div className="flex justify-between items-center mb-3">
                                        <div className="flex items-center gap-2">
                                            {getTypeIcon(s.searchType)}
                                            <span className="font-bold text-gray-800 group-hover:text-amber-600 transition-colors">"{s.query}"</span>
                                        </div>
                                        <span className="text-xs text-gray-400 font-mono flex items-center gap-1"><Clock className="w-3 h-3" /> {s.createdAt?.replace('T', ' ').split('.')[0]}</span>
                                    </div>
                                    <div className="text-xs text-gray-400 mb-3 line-clamp-1 border-l-2 border-gray-200 pl-2">
                                        策略: {s.aiKeywords || '智能混合'}
                                    </div>
                                    <div className="grid grid-cols-1 md:grid-cols-2 gap-2 pt-2 border-t border-gray-100">
                                        {JSON.parse(s.resultJson || '[]').slice(0, 2).map((item, idx) => (
                                            <div key={idx} className="flex items-center justify-between bg-gray-50 p-2 rounded hover:bg-amber-50 transition-colors">
                                                <span className="truncate text-xs text-gray-600 w-3/4">{item.title}</span><ExternalLink className="w-3 h-3 text-gray-400" />
                                            </div>
                                        ))}
                                    </div>
                                </div>
                            ))
                        )}
                    </div>
                </>
            )}
        </motion.div>
    );
}
