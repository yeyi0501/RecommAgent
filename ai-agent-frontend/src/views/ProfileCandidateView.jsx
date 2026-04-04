import React, { useState, useEffect } from 'react';
import { motion, AnimatePresence } from 'framer-motion';
import { Sparkles, CheckCircle2, Bot, Layers, ShoppingBag, Video, BookOpen, Hash, User, ChevronLeft, ChevronRight, MessageSquarePlus, RefreshCw, Loader2 } from 'lucide-react';

export default function ProfileCandidateView({ candidates, currentRound, onSelect, onRegenerate }) {
    // 状态：当前选中的垂域 Tab
    const [activeTab, setActiveTab] = useState('common');
    // 状态：当前查看的轮次 (默认为最新轮次)
    const [viewingRound, setViewingRound] = useState(currentRound);
    // 状态：不满意的原因
    const [feedback, setFeedback] = useState("");
    // 状态：是否正在重新生成中 (防止重复点击)
    const [isRegenerating, setIsRegenerating] = useState(false);

    // 当父组件更新 currentRound 时，自动切换到最新轮次，并重置提交状态
    useEffect(() => {
        setViewingRound(currentRound);
        setIsRegenerating(false); // 新的一轮生成完毕，重置按钮状态
        setFeedback(""); // 清空上一轮的输入
    }, [currentRound]);

    // 过滤出当前查看轮次的候选人 (通常是2个)
    const currentCandidates = candidates.filter(c => c.round === viewingRound);

    // 定义垂域配置
    const domains = [
        { id: 'common', label: '通用', icon: Layers },
        { id: 'ecommerce', label: '电商', icon: ShoppingBag },
        { id: 'video', label: '视频', icon: Video },
        { id: 'article', label: '阅读', icon: BookOpen },
    ];

    const maxRound = 3; // 系统限制最大轮次

    // 处理点击重生成
    const handleRegenerateClick = () => {
        if (!feedback.trim() || isRegenerating) return;
        setIsRegenerating(true); // 1. 立即设置状态为 true
        onRegenerate(feedback);  // 2. 触发父组件逻辑
    };

    return (
        <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            className="space-y-8 w-full max-w-6xl mx-auto pb-10"
        >
            {/* --- 顶部：标题与轮次导航 --- */}
            <div className="text-center space-y-4 relative">
                <div className="inline-flex items-center space-x-2 px-4 py-1.5 rounded-full bg-amber-50 border border-amber-200 text-amber-600 text-sm">
                    <Bot className="w-4 h-4" /> <span>AI Profiling Process</span>
                </div>

                <div className="flex items-center justify-center gap-6">
                    <button
                        onClick={() => setViewingRound(r => Math.max(1, r - 1))}
                        disabled={viewingRound <= 1}
                        className="p-2 rounded-full hover:bg-gray-100 disabled:opacity-30 disabled:cursor-not-allowed transition-colors"
                    >
                        <ChevronLeft className="w-6 h-6 text-gray-400" />
                    </button>

                    <div>
                        <h2 className="text-3xl font-bold text-gray-800">Round {viewingRound} / {currentRound}</h2>
                        <p className="text-gray-500 text-sm mt-1">
                            {viewingRound === currentRound
                                ? "请选择最符合您现状的一款画像"
                                : "正在查看历史生成记录"}
                        </p>
                    </div>

                    <button
                        onClick={() => setViewingRound(r => Math.min(currentRound, r + 1))}
                        disabled={viewingRound >= currentRound}
                        className="p-2 rounded-full hover:bg-gray-100 disabled:opacity-30 disabled:cursor-not-allowed transition-colors"
                    >
                        <ChevronRight className="w-6 h-6 text-gray-400" />
                    </button>
                </div>
            </div>

            {/* --- 中部：统一 Tab 切换栏 --- */}
            <div className="flex justify-center">
                <div className="flex p-1 bg-gray-100 rounded-xl border border-gray-200">
                    {domains.map((tab) => {
                        const Icon = tab.icon;
                        const isSelected = activeTab === tab.id;
                        return (
                            <button
                                key={tab.id}
                                onClick={() => setActiveTab(tab.id)}
                                className={`flex items-center gap-2 px-6 py-2.5 rounded-lg transition-all font-medium text-sm
                                    ${isSelected
                                    ? 'bg-amber-500 text-white shadow-lg shadow-amber-500/20'
                                    : 'text-gray-500 hover:text-gray-800 hover:bg-gray-50'
                                }`}
                            >
                                <Icon className="w-4 h-4" />
                                <span>{tab.label}</span>
                            </button>
                        );
                    })}
                </div>
            </div>

            {/* --- 主要内容区：卡片展示 --- */}
            <div className="grid grid-cols-1 md:grid-cols-2 gap-8 min-h-[500px]">
                <AnimatePresence mode='wait'>
                    {currentCandidates.map((candidate, idx) => {
                        // 1. 解析 keywordsJson 字符串
                        let parsedKeywords = { common: {}, ecommerce: {}, video: {}, article: {} };
                        try {
                            if (candidate.keywordsJson) {
                                parsedKeywords = typeof candidate.keywordsJson === 'string'
                                    ? JSON.parse(candidate.keywordsJson)
                                    : candidate.keywordsJson;
                            }
                        } catch (e) {
                            console.error("JSON Parse Error:", e);
                        }

                        // 2. 获取当前 Tab 的数据
                        const currentData = parsedKeywords[activeTab] || {};

                        // 3. 排序并截取 Top 8
                        const keywordsList = Object.entries(currentData)
                            .map(([key, value]) => ({ key, value: Number(value) || 0 }))
                            .sort((a, b) => b.value - a.value)
                            .slice(0, 8);

                        const isModelA = candidate.modelType === 'A';

                        return (
                            <motion.div
                                key={candidate.id}
                                initial={{ opacity: 0, y: 20 }}
                                animate={{ opacity: 1, y: 0 }}
                                exit={{ opacity: 0, y: -20 }}
                                transition={{ delay: idx * 0.1 }}
                                className="bg-white border border-gray-200 rounded-3xl p-6 shadow-sm flex flex-col relative overflow-hidden group hover:border-amber-300 transition-colors"
                            >
                                {/* 背景光效 */}
                                <div className={`absolute top-0 right-0 w-64 h-64 rounded-full blur-3xl -mr-20 -mt-20 pointer-events-none opacity-20 transition-colors ${isModelA ? 'bg-orange-300' : 'bg-amber-300'}`}></div>

                                {/* 头部信息 */}
                                <div className="flex justify-between items-start mb-6 relative z-10">
                                    <div className="flex items-center gap-3">
                                        <div className={`w-10 h-10 rounded-xl flex items-center justify-center font-bold text-lg ${isModelA ? 'bg-orange-100 text-orange-600' : 'bg-amber-100 text-amber-600'}`}>
                                            {isModelA ? 'A' : 'B'}
                                        </div>
                                        <div>
                                            <h3 className="text-gray-800 font-bold text-lg">
                                                {isModelA ? 'DeepInsight Model' : 'QwenAnalysis Model'}
                                            </h3>
                                            <div className="flex items-center gap-2 text-xs text-gray-400 font-mono">
                                                <span>Round {candidate.round}</span>
                                                <span className="w-1 h-1 bg-gray-300 rounded-full"></span>
                                                <span>{keywordsList.length} traits identified</span>
                                            </div>
                                        </div>
                                    </div>
                                </div>

                                {/* 描述摘要 */}
                                <div className="mb-6 relative z-10">
                                    <h4 className="text-xs font-bold text-gray-400 uppercase mb-2 flex items-center gap-1">
                                        <User className="w-3 h-3" /> Summary
                                    </h4>
                                    <p className="text-gray-600 text-sm leading-relaxed bg-gray-50 p-4 rounded-xl border border-gray-100 min-h-[80px]">
                                        {candidate.summary || "暂无描述"}
                                    </p>
                                </div>

                                {/* 关键词可视化 */}
                                <div className="flex-1 mb-8 relative z-10">
                                    <h4 className="text-xs font-bold text-gray-400 uppercase mb-3 flex items-center gap-1">
                                        <Hash className="w-3 h-3" /> {domains.find(d => d.id === activeTab)?.label} Traits
                                    </h4>
                                    <div className="space-y-3">
                                        {keywordsList.length > 0 ? keywordsList.map((item, i) => (
                                            <div key={i} className="group/bar">
                                                <div className="flex justify-between text-xs mb-1">
                                                    <span className="text-gray-600">{item.key}</span>
                                                    <span className="font-mono text-gray-400 group-hover/bar:text-amber-500 transition-colors">{item.value.toFixed(2)}</span>
                                                </div>
                                                <div className="h-1.5 bg-gray-100 rounded-full overflow-hidden">
                                                    <div
                                                        className={`h-full rounded-full transition-all duration-500 ${isModelA ? 'bg-orange-300 group-hover/bar:bg-orange-400' : 'bg-amber-300 group-hover/bar:bg-amber-400'}`}
                                                        style={{ width: `${Math.min(item.value * 20, 100)}%` }}
                                                    />
                                                </div>
                                            </div>
                                        )) : (
                                            <div className="text-center py-8 text-gray-400 text-sm italic border border-dashed border-gray-200 rounded-xl">
                                                该维度下暂无显著特征
                                            </div>
                                        )}
                                    </div>
                                </div>

                                {/* 选择按钮 - 正在生成时禁用 */}
                                <button
                                    onClick={() => onSelect(candidate.id)}
                                    disabled={isRegenerating}
                                    className={`w-full py-4 rounded-xl font-bold flex items-center justify-center gap-2 transition-all relative z-10 group/btn disabled:opacity-50 disabled:cursor-not-allowed
                                        ${isModelA
                                        ? 'bg-orange-500 hover:bg-orange-400 text-white shadow-lg shadow-orange-500/20'
                                        : 'bg-amber-500 hover:bg-amber-400 text-white shadow-lg shadow-amber-500/20'
                                    }`}
                                >
                                    <CheckCircle2 className="w-5 h-5 group-hover/btn:scale-110 transition-transform" />
                                    <span>确认使用此画像</span>
                                </button>
                            </motion.div>
                        );
                    })}
                </AnimatePresence>
            </div>

            {/* --- 底部：不满意反馈与重生成 --- */}
            {viewingRound === currentRound && currentRound < maxRound && (
                <motion.div
                    initial={{ opacity: 0, y: 20 }}
                    animate={{ opacity: 1, y: 0 }}
                    className="mt-12 bg-white border border-gray-200 rounded-3xl p-8 shadow-sm"
                >
                    <div className="flex flex-col md:flex-row gap-6 items-start">
                        <div className="flex-1 space-y-2 w-full">
                            <h3 className="text-lg font-bold text-gray-800 flex items-center gap-2">
                                <MessageSquarePlus className="w-5 h-5 text-orange-400" />
                                对结果不满意？
                            </h3>
                            <p className="text-gray-500 text-sm">
                                请告诉 AI 您觉得哪里不准确（例如："我不是极简主义者，我更喜欢复古风"），AI 将基于您的反馈进行自我修正。
                                <span className="text-gray-400 ml-2">(剩余机会: {maxRound - currentRound})</span>
                            </p>
                            <textarea
                                value={feedback}
                                onChange={(e) => setFeedback(e.target.value)}
                                disabled={isRegenerating}
                                placeholder="请输入您的具体反馈意见..."
                                className="w-full mt-3 bg-gray-50 border border-gray-200 rounded-xl p-4 text-gray-800 placeholder-gray-400 focus:outline-none focus:border-orange-400 transition-colors h-24 resize-none disabled:opacity-50"
                            />
                        </div>
                        <button
                            onClick={handleRegenerateClick}
                            disabled={!feedback.trim() || isRegenerating}
                            className={`w-full md:w-auto px-8 py-4 font-bold rounded-xl shadow-lg transition-all flex items-center justify-center gap-2 shrink-0 md:self-end h-[136px]
                                ${isRegenerating
                                ? 'bg-orange-300 cursor-not-allowed text-white/70'
                                : 'bg-orange-500 hover:bg-orange-400 text-white shadow-orange-500/20'
                            }
                                disabled:bg-gray-100 disabled:text-gray-400 disabled:shadow-none
                            `}
                        >
                            {isRegenerating ? (
                                <Loader2 className="w-6 h-6 animate-spin" />
                            ) : (
                                <RefreshCw className={`w-5 h-5 ${feedback.trim() ? 'animate-spin-slow' : ''}`} />
                            )}
                            <div className="text-left">
                                <div className="text-sm">{isRegenerating ? 'Optimizing...' : 'Feedback &'}</div>
                                <div className="text-lg">{isRegenerating ? '请稍候' : 'Regenerate'}</div>
                            </div>
                        </button>
                    </div>
                </motion.div>
            )}

            {/* 达到最大轮次提示 */}
            {currentRound >= maxRound && viewingRound === currentRound && (
                <div className="text-center py-4 text-gray-400 text-sm">
                    已达到最大优化轮次，请从上方结果中选择最合适的一项。
                </div>
            )}
        </motion.div>
    );
}
