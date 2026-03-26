import React, { useState } from 'react';
import { motion } from 'framer-motion';
import {
    User, Sparkles, Target, Hash, Activity, CheckCircle2, RotateCw,
    ShoppingBag, Video, BookOpen, Layers, AlertCircle
} from 'lucide-react';

export default function ProfileView({ userProfile, onStartRecommend, onSwitchToThis }) {

    // 提取基础信息
    const summary = userProfile?.summary || "暂无描述信息";
    const isActive = userProfile?.isActive;
    const modelType = userProfile?.modelType;
    const round = userProfile?.round;

    // === 核心数据源 ===
    // userProfile.rawProfileData 可能是一个完整的 UserProfile 对象 (包含 commonKeywords 字段)
    // 也可能是一个解析后的 keywordsJson 对象 (包含 common 字段)
    const rawData = userProfile?.rawProfileData || {};

    // === 健壮的数据解析函数 ===
    const parseKeywords = (data) => {
        if (!data) return {};
        if (typeof data === 'object') return data;
        if (typeof data === 'string') {
            try {
                const parsed = JSON.parse(data);
                return typeof parsed === 'object' ? parsed : {};
            } catch (e) {
                return {};
            }
        }
        return {};
    };

    // === 增强的数据提取逻辑 ===
    // 目标：从 rawData 中提取出 map。
    // rawData 的形状可能是 { commonKeywords: {...} } (后端实体)
    // 也可能是 { common: {...} } (从 keywordsJson 解析)
    const extractKeywords = (sourceObj, domainKey) => {
        if (!sourceObj) return {};

        // 1. 尝试 UserProfile 实体字段名 (后端返回的 JSON 默认是 camelCase)
        // 例如: commonKeywords, ecommerceKeywords
        const entityKey = `${domainKey}Keywords`;
        if (sourceObj[entityKey]) {
            return parseKeywords(sourceObj[entityKey]);
        }

        // 2. 尝试 snake_case (如果后端配置了命名策略)
        const snakeKey = `${domainKey}_keywords`;
        if (sourceObj[snakeKey]) {
            return parseKeywords(sourceObj[snakeKey]);
        }

        // 3. 尝试 keywordsJson 结构 (例如 { common: {...} })
        // 这通常出现在查看 ProfileCandidate 历史快照时
        if (sourceObj[domainKey]) {
            return parseKeywords(sourceObj[domainKey]);
        }

        // 4. 尝试首字母大写 (Common, Ecommerce) - 防御性处理
        const capitalKey = domainKey.charAt(0).toUpperCase() + domainKey.slice(1);
        if (sourceObj[capitalKey]) {
            return parseKeywords(sourceObj[capitalKey]);
        }

        return {};
    };

    // 提取并标准化数据
    const commonKw = extractKeywords(rawData, 'common');
    const ecommerceKw = extractKeywords(rawData, 'ecommerce');
    const videoKw = extractKeywords(rawData, 'video');
    const articleKw = extractKeywords(rawData, 'article');

    // 状态：当前选中的垂域 Tab (默认为 Common)
    const [activeTab, setActiveTab] = useState('common');

    // 定义垂域配置
    const domains = [
        { id: 'common', label: '通用属性', icon: Layers, data: commonKw },
        { id: 'ecommerce', label: '电商消费', icon: ShoppingBag, data: ecommerceKw },
        { id: 'video', label: '视频娱乐', icon: Video, data: videoKw },
        { id: 'article', label: '阅读认知', icon: BookOpen, data: articleKw },
    ];

    // 获取当前 Tab 的关键词数据列表
    const currentDomain = domains.find(d => d.id === activeTab);
    const currentDataMap = currentDomain?.data || {};

    // 将 Map 转换为数组并排序 (Value 降序)
    const keywordsList = Object.entries(currentDataMap)
        .map(([key, value]) => {
            const numVal = parseFloat(value);
            return { key, value: isNaN(numVal) ? 0 : numVal };
        })
        .filter(item => item.value > 0) // 过滤掉权重为0的脏数据
        .sort((a, b) => b.value - a.value);

    // 提取 Top 6 用于左侧摘要展示
    const topKeywords = keywordsList.slice(0, 6);

    return (
        <motion.div
            initial={{ opacity: 0, y: 20 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -20 }}
            className="space-y-8"
        >
            <div className="text-center relative">
                {/* 状态标签 */}
                {isActive ? (
                    <div className="inline-flex items-center space-x-2 px-4 py-1.5 rounded-full bg-cyan-500/10 border border-cyan-500/20 text-cyan-400 text-sm mb-4">
                        <Sparkles className="w-4 h-4" /> <span>Profile Active (当前使用)</span>
                    </div>
                ) : (
                    <div className="inline-flex items-center space-x-2 px-4 py-1.5 rounded-full bg-slate-500/10 border border-slate-500/20 text-slate-400 text-sm mb-4">
                        <RotateCw className="w-4 h-4" /> <span>Historical Profile (历史记录)</span>
                    </div>
                )}

                <h2 className="text-3xl font-bold text-white">用户数字画像详情</h2>
                <div className="flex justify-center gap-3 mt-2 text-sm text-slate-500 font-mono">
                    {round && <span>Round {round}</span>}
                    {modelType && <span>| Model {modelType}</span>}
                </div>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-12 gap-6">
                {/* 左侧：核心描述与主要特征 */}
                <div className="md:col-span-8 bg-white/5 border border-white/10 rounded-3xl p-8 backdrop-blur-xl relative overflow-hidden group">
                    <div className={`absolute top-0 right-0 w-64 h-64 rounded-full blur-3xl -mr-20 -mt-20 pointer-events-none transition-colors ${isActive ? 'bg-cyan-500/5 group-hover:bg-cyan-500/10' : 'bg-slate-500/5 group-hover:bg-slate-500/10'}`}></div>

                    <div className="relative z-10 space-y-6">
                        <div className="flex items-start space-x-4">
                            <div className={`p-3 rounded-2xl bg-white/10 ${isActive ? 'text-cyan-400' : 'text-slate-400'}`}><User className="w-6 h-6" /></div>
                            <div>
                                <h4 className="text-slate-400 text-sm font-mono uppercase">AI Analysis Summary</h4>
                                <p className="text-lg md:text-xl font-medium mt-2 leading-relaxed text-slate-100">
                                    {summary || "暂无描述信息"}
                                </p>
                            </div>
                        </div>

                        <div className="pt-6 border-t border-white/5">
                            <h4 className="text-slate-500 text-xs font-bold uppercase mb-4 flex items-center gap-2">
                                <Activity className="w-4 h-4" /> Dominant Traits ({currentDomain?.label})
                            </h4>
                            <div className="flex flex-wrap gap-2">
                                {topKeywords.length > 0 ? topKeywords.map((item, i) => (
                                    <span
                                        key={i}
                                        className={`text-sm px-3 py-1.5 rounded-lg border font-medium ${isActive ? 'bg-black/20 border-white/10 text-cyan-300' : 'bg-white/5 border-white/5 text-slate-300'}`}
                                    >
                                        {item.key}
                                        <span className="ml-1.5 text-xs text-slate-500 border-l border-white/10 pl-1.5">{item.value.toFixed(1)}</span>
                                    </span>
                                )) : (
                                    <div className="flex items-center gap-2 text-amber-500/80 bg-amber-500/10 px-3 py-2 rounded-lg text-sm">
                                        <AlertCircle className="w-4 h-4" />
                                        <span>该维度暂无数据 (可能是后台数据格式未对应)</span>
                                    </div>
                                )}
                            </div>
                        </div>
                    </div>
                </div>

                {/* 右侧：全量特征分布与操作栏 */}
                <div className="md:col-span-4 bg-gradient-to-b from-white/5 to-transparent border border-white/10 rounded-3xl p-6 backdrop-blur-xl flex flex-col">
                    <div className="flex items-center justify-between mb-4">
                        <h4 className="text-slate-400 text-sm font-bold uppercase flex items-center gap-2">
                            <Hash className="w-4 h-4" /> Distribution
                        </h4>
                    </div>

                    {/* Tab 切换栏 */}
                    <div className="flex p-1 bg-black/20 rounded-xl mb-4">
                        {domains.map((tab) => {
                            const Icon = tab.icon;
                            const isSelected = activeTab === tab.id;
                            return (
                                <button
                                    key={tab.id}
                                    onClick={() => setActiveTab(tab.id)}
                                    className={`flex-1 flex items-center justify-center py-2 rounded-lg transition-all ${isSelected ? 'bg-white/10 text-cyan-400 shadow-sm' : 'text-slate-500 hover:text-slate-300'}`}
                                    title={tab.label}
                                >
                                    <Icon className="w-4 h-4" />
                                </button>
                            );
                        })}
                    </div>

                    {/* 列表区域 */}
                    <div className="flex-1 space-y-4 overflow-y-auto pr-2 max-h-[300px] custom-scrollbar mb-6 min-h-[200px]">
                        {keywordsList.length > 0 ? keywordsList.map((item, i) => (
                            <div key={i} className="group">
                                <div className="flex justify-between text-xs mb-1">
                                    <span className="text-slate-300 group-hover:text-white transition-colors">{item.key}</span>
                                    <span className="font-mono text-slate-500">{item.value.toFixed(2)}</span>
                                </div>
                                <div className="h-1.5 bg-white/5 rounded-full overflow-hidden">
                                    <div
                                        className={`h-full rounded-full transition-colors ${isActive ? 'bg-cyan-500/50 group-hover:bg-cyan-400' : 'bg-slate-500/50 group-hover:bg-slate-400'}`}
                                        style={{ width: `${Math.min(item.value * 20, 100)}%` }}
                                    />
                                </div>
                            </div>
                        )) : (
                            <div className="flex flex-col items-center justify-center h-full text-slate-500 space-y-2">
                                <Hash className="w-8 h-8 opacity-20" />
                                <p className="text-sm">暂无数据</p>
                                <p className="text-xs text-slate-600 text-center px-4">
                                    未能读取到标签数据
                                </p>
                            </div>
                        )}
                    </div>

                    {/* 底部按钮区域 */}
                    {isActive ? (
                        <button
                            onClick={onStartRecommend}
                            className="w-full py-3 bg-cyan-500 rounded-xl font-bold hover:bg-cyan-400 transition-colors shadow-lg shadow-cyan-500/20 text-black flex items-center justify-center gap-2"
                        >
                            <Target className="w-4 h-4" />
                            进入推荐中心
                        </button>
                    ) : (
                        <div className="space-y-3">
                            <button
                                onClick={onSwitchToThis}
                                className="w-full py-3 bg-white/10 border border-white/20 rounded-xl font-bold hover:bg-white/20 hover:border-white/40 transition-all text-white flex items-center justify-center gap-2"
                            >
                                <CheckCircle2 className="w-4 h-4" />
                                切换至此画像
                            </button>
                            <button
                                onClick={onStartRecommend}
                                className="w-full py-2 text-sm text-slate-500 hover:text-slate-300 transition-colors"
                            >
                                仅查看，返回推荐
                            </button>
                        </div>
                    )}
                </div>
            </div>
        </motion.div>
    );
}