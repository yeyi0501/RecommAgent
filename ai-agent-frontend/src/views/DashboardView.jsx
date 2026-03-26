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
        if (type === 'COMMODITY') return <ShoppingBag className="w-4 h-4 text-orange-400" />;
        if (type === 'VIDEO') return <Youtube className="w-4 h-4 text-red-400" />;
        if (type === 'KNOWLEDGE') return <BookOpen className="w-4 h-4 text-blue-400" />;
        return <Search className="w-4 h-4" />;
    };

    return (
        <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} className="space-y-8">
            <div className="flex flex-col md:flex-row justify-between items-center gap-4">
                <h2 className="text-2xl font-bold flex items-center gap-2 text-white">
                    <History className="text-cyan-400" /> 个人数字档案
                </h2>
                <div className="flex gap-3">
                    <button onClick={onGoToQuiz} className="px-4 py-2 bg-white/10 hover:bg-white/20 rounded-lg text-sm transition-colors flex items-center gap-2 text-white">
                        <RefreshCw className="w-4 h-4" />
                        <span>{activeProfile ? "迭代画像 (重新评测)" : "立即开启评测"}</span>
                    </button>
                    {activeProfile && (
                        <button onClick={onGoToRecommend} className="px-4 py-2 bg-cyan-500 hover:bg-cyan-400 text-black font-bold rounded-lg text-sm transition-colors flex items-center gap-2">
                            <ShoppingBag className="w-4 h-4" /><span>前往推荐中心</span>
                        </button>
                    )}
                </div>
            </div>

            {isLoading ? (
                <div className="py-20 text-center text-slate-500 animate-pulse">正在同步云端数据...</div>
            ) : !activeProfile && candidates.length === 0 ? (
                <div className="bg-white/5 border-2 border-dashed border-white/10 rounded-3xl p-12 text-center space-y-4">
                    <p className="text-slate-400 max-w-md mx-auto">您还没有建立个人画像。</p>
                </div>
            ) : (
                <>
                    <div className="flex bg-white/5 rounded-xl p-1 w-fit border border-white/5">
                        <button onClick={() => setActiveTab('search')} className={`px-6 py-2 rounded-lg text-sm font-medium transition-colors ${activeTab === 'search' ? 'bg-cyan-500 text-black shadow-lg' : 'text-slate-400 hover:text-white'}`}>推荐历史</button>
                        <button onClick={() => setActiveTab('profile')} className={`px-6 py-2 rounded-lg text-sm font-medium transition-colors ${activeTab === 'profile' ? 'bg-cyan-500 text-black shadow-lg' : 'text-slate-400 hover:text-white'}`}>画像记录</button>
                    </div>

                    <div className="grid gap-4">
                        {activeTab === 'profile' ? (
                            candidates.map((c, i) => {
                                const isActive = currentUserProfileId ? c.id === currentUserProfileId : c.hasSelected;
                                return (
                                    <div
                                        key={i}
                                        onClick={() => onViewProfile(c)}
                                        className={`bg-white/5 border rounded-2xl p-6 transition-all group relative overflow-hidden cursor-pointer
                                            ${isActive ? 'border-cyan-500/50 bg-cyan-500/5' : 'border-white/10 hover:border-white/30 hover:bg-white/10'}`}
                                    >
                                        <div className="flex justify-between mb-3 relative z-10">
                                            <div className="flex items-center gap-2">
                                                <span className="text-slate-400 font-mono text-xs border border-white/10 px-2 py-0.5 rounded">Round {c.round}</span>
                                                <span className={`text-xs px-2 py-0.5 rounded font-bold ${c.modelType === 'A' ? 'text-blue-400 bg-blue-500/10' : 'text-purple-400 bg-purple-500/10'}`}>
                                                    Model {c.modelType}
                                                </span>
                                            </div>
                                            {isActive ? (
                                                <span className="flex items-center gap-1 text-xs text-cyan-400 font-medium bg-cyan-950/30 px-2 py-1 rounded border border-cyan-500/30">
                                                    <CheckCircle2 className="w-3 h-3" /> 当前使用
                                                </span>
                                            ) : (
                                                <button
                                                    onClick={(e) => { e.stopPropagation(); onSwitchProfile(c.id); }}
                                                    className="flex items-center gap-1 text-xs text-slate-500 hover:text-white font-medium bg-white/5 hover:bg-white/10 px-2 py-1 rounded border border-white/10 transition-colors"
                                                >
                                                    <RotateCw className="w-3 h-3" /> 切换至此
                                                </button>
                                            )}
                                        </div>
                                        <p className="text-slate-300 line-clamp-2 relative z-10 group-hover:text-slate-200 transition-colors">{c.summary}</p>
                                        <div className="mt-3 text-xs text-slate-500 font-mono relative z-10 flex justify-between">
                                            <span>{c.createdAt?.replace('T', ' ').split('.')[0]}</span>
                                            <span className="text-cyan-500/0 group-hover:text-cyan-500 transition-colors text-[10px] uppercase font-bold tracking-wider">Click details</span>
                                        </div>
                                    </div>
                                );
                            })
                        ) : (
                            searches.map((s, i) => (
                                <div key={i} onClick={() => onViewSearch(s)} className="bg-white/5 border border-white/10 rounded-2xl p-6 hover:bg-white/10 transition-colors cursor-pointer group relative">
                                    {!s.hasRead && <div className="absolute top-4 right-4 w-2 h-2 bg-red-500 rounded-full animate-pulse shadow-[0_0_10px_red]" />}

                                    <div className="flex justify-between items-center mb-3">
                                        <div className="flex items-center gap-2">
                                            {getTypeIcon(s.searchType)}
                                            <span className="font-bold text-white group-hover:text-cyan-400 transition-colors">"{s.query}"</span>
                                        </div>
                                        <span className="text-xs text-slate-500 font-mono flex items-center gap-1"><Clock className="w-3 h-3" /> {s.createdAt?.replace('T', ' ').split('.')[0]}</span>
                                    </div>
                                    <div className="text-xs text-slate-500 mb-3 line-clamp-1 border-l-2 border-white/10 pl-2">
                                        策略: {s.aiKeywords || '智能混合'}
                                    </div>
                                    <div className="grid grid-cols-1 md:grid-cols-2 gap-2 pt-2 border-t border-white/5">
                                        {JSON.parse(s.resultJson || '[]').slice(0, 2).map((item, idx) => (
                                            <div key={idx} className="flex items-center justify-between bg-black/20 p-2 rounded hover:bg-cyan-500/10 transition-colors">
                                                <span className="truncate text-xs text-slate-300 w-3/4">{item.title}</span><ExternalLink className="w-3 h-3 text-slate-500" />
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