import React, { useState, useRef } from 'react';
import { motion, AnimatePresence } from 'framer-motion';
import {
    ShoppingBag, Youtube, Search, Loader2, Sparkles, ExternalLink,
    RefreshCw, ThumbsUp, ThumbsDown, MessageCircleQuestion, Image as ImageIcon, X, XCircle,
    BookOpen
} from 'lucide-react';

export default function RecommendView({
                                          searchType,
                                          handleSearchTypeChange,
                                          searchQuery,
                                          setSearchQuery,
                                          handleRecommend,
                                          loading,
                                          results,
                                          onBack,
                                          onFeedback,
                                          hasNewResults,
                                          clarificationQuestion,
                                          onCancel // 【新增接收】
                                      }) {
    const [feedbackStatus, setFeedbackStatus] = useState({});
    const [clarificationReply, setClarificationReply] = useState("");
    const [selectedImage, setSelectedImage] = useState(null);
    const fileInputRef = useRef(null);

    const handleClickFeedback = (index, item, type) => {
        if (feedbackStatus[index]) return;
        setFeedbackStatus(prev => ({ ...prev, [index]: type }));
        onFeedback(item, type);
    };

    const handleImageSelect = (e) => {
        if (e.target.files && e.target.files[0]) {
            setSelectedImage(e.target.files[0]);
        }
    };

    const clearImage = () => {
        setSelectedImage(null);
        if (fileInputRef.current) fileInputRef.current.value = "";
    };

    const handleClarificationSubmit = () => {
        if (!clarificationReply.trim()) return;
        const newQuery = `${searchQuery} (补充说明: ${clarificationReply})`;
        setSearchQuery(newQuery);
        handleRecommend(newQuery, selectedImage);
        setClarificationReply("");
    };

    const onSearchClick = () => {
        if (!searchQuery && !selectedImage) return;
        handleRecommend(searchQuery, selectedImage);
    };

    // 【新增】终止确认逻辑
    const handleStopClick = () => {
        if (window.confirm("确定要放弃本次搜索吗？\n放弃后将无法获得推荐结果。")) {
            onCancel();
        }
    };

    const renderMetric = (item) => {
        const val = Number(item.priceOrDuration);
        if (searchType === 'COMMODITY') {
            return `¥${Number.isInteger(val) ? val : val.toFixed(2)}`;
        }
        if (searchType === 'VIDEO') {
            return `${val.toFixed(1)} min`;
        }
        if (searchType === 'KNOWLEDGE') {
            return "Article";
        }
        return val;
    };

    return (
        <motion.div
            initial={{ opacity: 0, y: 20 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -20 }}
            className="space-y-8 pb-20"
        >
            <AnimatePresence>
                {hasNewResults && (
                    <motion.div
                        initial={{ opacity: 0, y: -10 }}
                        animate={{ opacity: 1, y: 0 }}
                        exit={{ opacity: 0, y: -10 }}
                        className="bg-cyan-500/10 border border-cyan-500/20 text-cyan-400 px-4 py-3 rounded-xl flex items-center justify-between shadow-lg shadow-cyan-500/10"
                    >
                        <div className="flex items-center gap-2">
                            <Sparkles className="w-4 h-4 animate-pulse" />
                            <span className="font-medium">AI 已为您找到新的推荐结果</span>
                        </div>
                    </motion.div>
                )}
            </AnimatePresence>

            {/* AI 澄清交互 */}
            <AnimatePresence>
                {clarificationQuestion && !loading && (
                    <motion.div
                        initial={{ opacity: 0, scale: 0.95 }}
                        animate={{ opacity: 1, scale: 1 }}
                        exit={{ opacity: 0, scale: 0.95 }}
                        className="bg-gradient-to-br from-orange-500/10 to-red-500/5 border border-orange-500/30 p-6 rounded-2xl flex flex-col gap-4 shadow-xl backdrop-blur-md"
                    >
                        <div className="flex items-center gap-3 text-orange-400">
                            <div className="p-2 bg-orange-500/20 rounded-full">
                                <MessageCircleQuestion className="w-6 h-6" />
                            </div>
                            <span className="font-bold text-lg">需要进一步确认您的需求</span>
                        </div>
                        <p className="text-slate-200 text-lg leading-relaxed pl-1">{clarificationQuestion}</p>
                        <div className="flex gap-3 mt-2">
                            <input
                                type="text"
                                className="flex-1 bg-black/30 border border-white/10 rounded-xl px-5 py-3 focus:border-orange-500/50 outline-none text-white placeholder-slate-500 transition-all"
                                placeholder="请输入您的具体需求..."
                                value={clarificationReply}
                                onChange={(e) => setClarificationReply(e.target.value)}
                                onKeyDown={(e) => e.key === 'Enter' && handleClarificationSubmit()}
                                autoFocus
                            />
                            <button
                                onClick={handleClarificationSubmit}
                                className="bg-orange-500 hover:bg-orange-400 text-black font-bold px-8 py-3 rounded-xl transition-all hover:scale-105 active:scale-95 shadow-lg shadow-orange-500/20"
                            >
                                发送
                            </button>
                        </div>
                    </motion.div>
                )}
            </AnimatePresence>

            <div className="bg-white/5 border border-white/10 rounded-3xl p-5 flex flex-col md:flex-row items-stretch gap-4 backdrop-blur-xl relative z-10">
                <div className="flex bg-black/20 rounded-2xl p-1.5 shrink-0 overflow-x-auto border border-white/5">
                    <button
                        onClick={() => handleSearchTypeChange('COMMODITY')}
                        className={`px-5 py-3 rounded-xl text-sm font-medium transition-all flex items-center space-x-2 whitespace-nowrap ${searchType === 'COMMODITY' ? 'bg-white text-black shadow-lg scale-100' : 'text-slate-400 hover:text-white hover:bg-white/10 scale-95'}`}
                    >
                        <ShoppingBag className="w-4 h-4" /> <span>当当购物</span>
                    </button>
                    <button
                        onClick={() => handleSearchTypeChange('VIDEO')}
                        className={`px-5 py-3 rounded-xl text-sm font-medium transition-all flex items-center space-x-2 whitespace-nowrap ${searchType === 'VIDEO' ? 'bg-white text-black shadow-lg scale-100' : 'text-slate-400 hover:text-white hover:bg-white/10 scale-95'}`}
                    >
                        <Youtube className="w-4 h-4" /> <span>B站视频</span>
                    </button>
                    {/* ============ 新增知乎按钮 ============ */}
                    <button
                        onClick={() => handleSearchTypeChange('KNOWLEDGE')}
                        className={`px-5 py-3 rounded-xl text-sm font-medium transition-all flex items-center space-x-2 whitespace-nowrap ${searchType === 'KNOWLEDGE' ? 'bg-white text-black shadow-lg scale-100' : 'text-slate-400 hover:text-white hover:bg-white/10 scale-95'}`}
                    >
                        <BookOpen className="w-4 h-4" /> <span>知乎探索</span>
                    </button>
                </div>

                <div className="relative flex-1 flex flex-col gap-3">
                    <div className="flex items-center gap-2 w-full">
                        <input
                            type="file"
                            ref={fileInputRef}
                            className="hidden"
                            accept="image/*"
                            onChange={handleImageSelect}
                        />
                        <button
                            onClick={() => fileInputRef.current?.click()}
                            className={`p-3.5 rounded-2xl border transition-all hover:scale-105 active:scale-95 shrink-0 ${selectedImage ? 'bg-cyan-500/20 border-cyan-500 text-cyan-400 shadow-[0_0_15px_rgba(6,182,212,0.3)]' : 'bg-white/5 border-white/10 text-slate-400 hover:text-white hover:bg-white/10'}`}
                            title="上传图片进行多模态搜索"
                        >
                            <ImageIcon className="w-5 h-5" />
                        </button>

                        <div className="relative flex-1">
                            <Search className="absolute left-4 top-1/2 -translate-y-1/2 w-5 h-5 text-slate-500" />
                            <input
                                type="text"
                                // ============ 增加对知乎的 placeholder 提示 ============
                                placeholder={
                                    selectedImage ? "关于这张图片，您想了解什么？" :
                                        (searchType === 'COMMODITY' ? "想买什么？(如: 畅销小说、蓝牙耳机)"  :
                                            searchType === 'VIDEO' ? "想看什么？(如: 适合新手的健身教程)" :
                                                "想了解什么知识？(如: 2025年AI发展趋势)")
                                }
                                className="w-full bg-white/5 border border-white/10 rounded-2xl py-3.5 pl-12 pr-4 focus:outline-none focus:border-cyan-500/50 focus:bg-white/10 transition-all text-white placeholder-slate-500"
                                value={searchQuery}
                                onChange={(e) => setSearchQuery(e.target.value)}
                                onKeyDown={(e) => e.key === 'Enter' && onSearchClick()}
                            />
                        </div>
                    </div>

                    <AnimatePresence>
                        {selectedImage && (
                            <motion.div
                                initial={{ opacity: 0, height: 0, marginTop: 0 }}
                                animate={{ opacity: 1, height: 'auto', marginTop: 8 }}
                                exit={{ opacity: 0, height: 0, marginTop: 0 }}
                                className="relative w-fit overflow-hidden"
                            >
                                <div className="relative group">
                                    <img
                                        src={URL.createObjectURL(selectedImage)}
                                        alt="Preview"
                                        className="h-24 w-auto rounded-xl border border-white/20 shadow-xl object-cover"
                                    />
                                    <button
                                        onClick={clearImage}
                                        className="absolute -top-2 -right-2 bg-red-500 hover:bg-red-600 text-white p-1 rounded-full shadow-lg transition-colors z-10"
                                    >
                                        <X className="w-3 h-3"/>
                                    </button>
                                </div>
                            </motion.div>
                        )}
                    </AnimatePresence>
                </div>

                {/* 按钮区域：加载时显示取消按钮 */}
                {loading ? (
                    <button
                        onClick={handleStopClick}
                        className="w-full md:w-auto px-8 py-3.5 bg-red-500/10 border border-red-500/20 text-red-400 rounded-2xl font-bold hover:bg-red-500/20 transition-all hover:scale-[1.02] active:scale-95 flex items-center justify-center space-x-2 shrink-0 self-start md:h-[58px] animate-pulse"
                    >
                        <XCircle className="w-5 h-5" />
                        <span>停止生成</span>
                    </button>
                ) : (
                    <button
                        disabled={!searchQuery && !selectedImage}
                        onClick={onSearchClick}
                        className="w-full md:w-auto px-8 py-3.5 bg-gradient-to-r from-cyan-500 to-blue-500 rounded-2xl font-bold disabled:opacity-50 disabled:cursor-not-allowed hover:shadow-lg hover:shadow-cyan-500/20 transition-all hover:scale-[1.02] active:scale-95 flex items-center justify-center space-x-2 text-white shadow-md shrink-0 self-start md:h-[58px]"
                    >
                        <Sparkles className="w-5 h-5" />
                        <span>AI 检索</span>
                    </button>
                )}
            </div>

            <div className="grid grid-cols-1 md:grid-cols-2 gap-6 min-h-[200px]">
                {results.length === 0 && !loading && !clarificationQuestion && (
                    <div className="col-span-full flex flex-col items-center justify-center py-20 border-2 border-dashed border-white/5 rounded-3xl bg-white/[0.02]">
                        <div className="p-4 bg-white/5 rounded-full mb-4">
                            <Sparkles className="w-8 h-8 text-slate-600" />
                        </div>
                        <p className="text-slate-500 font-medium">Agent 等待指令中...</p>
                    </div>
                )}

                {results.map((item, idx) => (
                    <motion.div
                        key={idx}
                        initial={{ opacity: 0, x: -20 }}
                        animate={{ opacity: 1, x: 0 }}
                        transition={{ delay: idx * 0.05 }}
                        className="group bg-white/5 border border-white/10 rounded-3xl p-6 hover:bg-white/10 hover:border-cyan-500/30 transition-all flex flex-col justify-between relative overflow-hidden"
                    >
                        <div className="absolute top-0 right-0 w-32 h-32 bg-cyan-500/5 rounded-bl-full -mr-10 -mt-10 pointer-events-none transition-all group-hover:bg-cyan-500/10" />

                        <div className="space-y-4 relative z-10">
                            <div className="flex justify-between items-start">
                                <span className="px-2.5 py-1 rounded-lg bg-black/20 text-[10px] text-slate-400 font-mono uppercase border border-white/5 tracking-wider backdrop-blur-md">
                                    {item.source || 'UNKNOWN'}
                                </span>
                                <span className="text-cyan-400 font-mono font-bold text-lg drop-shadow-[0_0_10px_rgba(34,211,238,0.3)]">
                                    {renderMetric(item)}
                                </span>
                            </div>

                            <div>
                                <h3 className="font-medium text-lg leading-snug group-hover:text-cyan-300 transition-colors line-clamp-2 text-slate-100">
                                    {item.title}
                                </h3>
                                {item.description && (
                                    <p className="text-sm text-slate-500 mt-2 line-clamp-2 leading-relaxed">
                                        {item.description}
                                    </p>
                                )}
                            </div>
                        </div>

                        <div className="mt-6 flex items-center justify-between relative z-10 pt-4 border-t border-white/5">
                            <div className="flex space-x-2">
                                <button
                                    onClick={() => handleClickFeedback(idx, item, 'like')}
                                    className={`p-2.5 rounded-full transition-all active:scale-90 ${feedbackStatus[idx] === 'like' ? 'bg-green-500/20 text-green-400' : 'bg-white/5 hover:bg-white/10 text-slate-500 hover:text-green-400'}`}
                                >
                                    <ThumbsUp className="w-4 h-4" />
                                </button>
                                <button
                                    onClick={() => handleClickFeedback(idx, item, 'dislike')}
                                    className={`p-2.5 rounded-full transition-all active:scale-90 ${feedbackStatus[idx] === 'dislike' ? 'bg-red-500/20 text-red-400' : 'bg-white/5 hover:bg-white/10 text-slate-500 hover:text-red-400'}`}
                                >
                                    <ThumbsDown className="w-4 h-4" />
                                </button>
                            </div>

                            <a
                                href={item.url}
                                target="_blank"
                                rel="noopener noreferrer"
                                className="flex items-center space-x-1.5 text-xs font-bold uppercase tracking-widest text-slate-400 group-hover:text-white transition-colors bg-white/5 px-4 py-2 rounded-full hover:bg-cyan-500 hover:border-transparent border border-transparent"
                            >
                                <span>前往详情</span>
                                <ExternalLink className="w-3.5 h-3.5" />
                            </a>
                        </div>
                    </motion.div>
                ))}
            </div>

            <div className="pt-12 text-center">
                <button
                    onClick={onBack}
                    className="px-6 py-2.5 rounded-full border border-white/10 text-slate-500 hover:text-white hover:border-white/30 hover:bg-white/5 transition-all flex items-center mx-auto space-x-2 text-sm"
                >
                    <RefreshCw className="w-4 h-4" /> <span>返回</span>
                </button>
            </div>
        </motion.div>
    );
}