import React from 'react';
import { motion } from 'framer-motion';
import { Cpu, ChevronRight, Sparkles, ShoppingBag } from 'lucide-react';

export default function WelcomeView({ onStart, hasProfile, onBackToRecommend }) {
    return (
        <motion.div
            initial={{ opacity: 0, y: 20 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -20 }}
            className="text-center space-y-8 py-20"
        >
            <div className="inline-block p-4 rounded-2xl bg-gradient-to-br from-amber-100 to-yellow-100 border border-amber-200 mb-4 shadow-[0_0_50px_rgba(245,158,11,0.15)]">
                <Cpu className="w-16 h-16 text-amber-500" />
            </div>
            <h1 className="text-5xl md:text-6xl font-bold tracking-tight bg-clip-text text-transparent bg-gradient-to-r from-gray-800 via-amber-700 to-gray-500">
                多维 AI 智能推荐
            </h1>
            <p className="text-gray-500 text-lg max-w-lg mx-auto leading-relaxed">
                Agent 集群已就绪。通过深度画像分析与全网实时数据聚合，为您定制独一无二的消费与娱乐方案。
            </p>

            <div className="pt-8 flex flex-col items-center gap-4">
                <button
                    onClick={onStart}
                    className="px-10 py-4 bg-amber-500 text-white font-bold text-lg rounded-full hover:bg-amber-400 transition-all hover:scale-105 active:scale-95 flex items-center space-x-3 shadow-xl hover:shadow-amber-400/20 group"
                >
                    <Sparkles className="w-5 h-5 group-hover:animate-spin-slow" />
                    <span>{hasProfile ? "重新建立画像" : "开启画像评测"}</span>
                    <ChevronRight className="w-5 h-5 group-hover:translate-x-1 transition-transform" />
                </button>

                {/* 如果已有画像，允许返回推荐页 */}
                {hasProfile && (
                    <button
                        onClick={onBackToRecommend}
                        className="px-8 py-3 bg-gray-100 border border-gray-200 text-gray-600 font-medium rounded-full hover:bg-gray-200 hover:text-gray-800 transition-all flex items-center space-x-2"
                    >
                        <ShoppingBag className="w-4 h-4" />
                        <span>返回推荐中心</span>
                    </button>
                )}
            </div>
        </motion.div>
    );
}
