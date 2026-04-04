import React, { useState, useEffect } from 'react';
import { motion, AnimatePresence } from 'framer-motion';
import { ChevronRight, ChevronLeft, Target, ArrowLeft, Check, CheckSquare } from 'lucide-react';

export default function QuestionnaireView({ questions, currentIdx, onAnswer, onPrev, onExit }) {
    const currentQuestion = questions[currentIdx];
    const isFirst = currentIdx === 0;

    // 多选和文本题的状态管理
    const [selectedOptions, setSelectedOptions] = useState([]);
    const [textInput, setTextInput] = useState('');

    // 每次题目切换时重置状态
    useEffect(() => {
        setSelectedOptions([]);
        setTextInput('');
    }, [currentIdx]);

    // 处理多选点击
    const toggleOption = (opt) => {
        if (selectedOptions.includes(opt)) {
            setSelectedOptions(selectedOptions.filter(o => o !== opt));
        } else {
            setSelectedOptions([...selectedOptions, opt]);
        }
    };

    // 提交多选或文本
    const handleSubmit = () => {
        if (currentQuestion.type === 'text') {
            if (textInput.trim()) onAnswer(textInput);
        } else if (currentQuestion.type === 'multiple') {
            if (selectedOptions.length > 0) onAnswer(selectedOptions.join(', '));
        }
    };

    const isNextDisabled = () => {
        if (currentQuestion.type === 'text') return !textInput.trim();
        if (currentQuestion.type === 'multiple') return selectedOptions.length === 0;
        return false;
    };

    return (
        <motion.div
            initial={{ opacity: 0, y: 20 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -20 }}
            className="space-y-8 w-full max-w-5xl mx-auto flex flex-col h-full justify-center"
        >
            <div className="flex justify-between items-end border-b border-gray-200 pb-4">
                <div>
                    <span className="text-amber-500 text-xs font-mono uppercase tracking-widest flex items-center gap-2">
                        <Target className="w-3 h-3" />
                        AI Profiling
                    </span>
                    <h2 className="text-2xl font-bold mt-2 text-gray-800">
                        {currentQuestion.category} <span className="text-gray-400 font-normal">Analysis</span>
                    </h2>
                </div>
                <span className="text-gray-400 font-mono text-xl">{currentIdx + 1} <span className="text-sm text-gray-300">/ {questions.length}</span></span>
            </div>

            {/* 进度条 */}
            <div className="h-1 w-full bg-gray-100 rounded-full overflow-hidden">
                <motion.div
                    initial={{ width: 0 }}
                    animate={{ width: `${((currentIdx + 1) / questions.length) * 100}%` }}
                    className="h-full bg-gradient-to-r from-amber-400 to-yellow-400"
                />
            </div>

            <div className="space-y-6">
                <h3 className="text-xl md:text-2xl font-medium leading-relaxed text-gray-800">
                    {currentQuestion.text}
                    {currentQuestion.type === 'multiple' && <span className="text-sm text-amber-500 ml-2 font-normal">(可多选)</span>}
                </h3>

                {/* 选项渲染区域 */}
                <div className={`grid grid-cols-1 ${currentQuestion.type === 'text' ? '' : 'md:grid-cols-2'} gap-4`}>

                    {/* CASE 1: 文本输入 */}
                    {currentQuestion.type === 'text' && (
                        <div className="w-full">
                            <textarea
                                value={textInput}
                                onChange={(e) => setTextInput(e.target.value)}
                                placeholder="请输入您的回答..."
                                className="w-full p-6 h-40 rounded-2xl bg-white border border-gray-200 text-gray-800 placeholder-gray-400 focus:outline-none focus:border-amber-400 focus:bg-amber-50/30 transition-all resize-none text-lg shadow-sm"
                            />
                        </div>
                    )}

                    {/* CASE 2 & 3: 单选/多选 */}
                    {currentQuestion.type !== 'text' && currentQuestion.options.map((opt, i) => {
                        const isSelected = selectedOptions.includes(opt);
                        return (
                            <motion.button
                                initial={{ opacity: 0, x: -20 }}
                                animate={{ opacity: 1, x: 0 }}
                                transition={{ delay: i * 0.05 }}
                                key={i}
                                onClick={() => {
                                    if (currentQuestion.type === 'multiple') {
                                        toggleOption(opt);
                                    } else {
                                        onAnswer(opt);
                                    }
                                }}
                                className={`w-full p-6 text-left rounded-2xl border transition-all group flex justify-between items-center h-full shadow-sm
                                    ${isSelected
                                    ? 'bg-amber-50 border-amber-400 text-gray-800'
                                    : 'bg-white border-gray-200 hover:border-amber-300 hover:bg-amber-50/50 text-gray-600 hover:text-gray-800'
                                }`}
                            >
                                <span className="text-lg">{opt}</span>

                                {currentQuestion.type === 'multiple' ? (
                                    <div className={`w-6 h-6 rounded border flex items-center justify-center transition-colors ${isSelected ? 'bg-amber-500 border-amber-500' : 'border-gray-300 group-hover:border-amber-400'}`}>
                                        {isSelected && <Check className="w-4 h-4 text-white" />}
                                    </div>
                                ) : (
                                    <ChevronRight className="w-5 h-5 opacity-0 group-hover:opacity-100 transition-opacity text-amber-500 shrink-0" />
                                )}
                            </motion.button>
                        );
                    })}
                </div>

                {/* 底部按钮 (仅在多选或文本模式下显示) */}
                {(currentQuestion.type === 'multiple' || currentQuestion.type === 'text') && (
                    <div className="flex justify-end">
                        <button
                            onClick={handleSubmit}
                            disabled={isNextDisabled()}
                            className={`px-8 py-3 rounded-xl font-bold flex items-center space-x-2 transition-all
                                ${isNextDisabled()
                                ? 'bg-gray-100 text-gray-400 cursor-not-allowed'
                                : 'bg-amber-500 text-white hover:bg-amber-400 shadow-lg shadow-amber-500/20'
                            }`}
                        >
                            <span>确认，下一题</span>
                            <ChevronRight className="w-4 h-4" />
                        </button>
                    </div>
                )}
            </div>

            {/* 底部导航栏 */}
            <div className="pt-8 flex justify-between items-center border-t border-gray-200 mt-4">
                <div className="flex gap-4">
                    <button
                        onClick={onExit}
                        className="text-gray-400 hover:text-red-400 flex items-center space-x-2 transition-colors text-sm px-4 py-2 hover:bg-red-50 rounded-lg"
                    >
                        <ChevronLeft className="w-4 h-4" /> <span>退出</span>
                    </button>

                    <button
                        onClick={onPrev}
                        disabled={isFirst}
                        className={`flex items-center space-x-2 transition-colors text-sm px-4 py-2 rounded-lg ${isFirst ? 'text-gray-300 cursor-not-allowed' : 'text-gray-500 hover:text-gray-800 hover:bg-gray-100'}`}
                    >
                        <ArrowLeft className="w-4 h-4" /> <span>上一题</span>
                    </button>
                </div>

                <div className="text-gray-400 text-xs">
                    {currentQuestion.type === 'single' ? '点击选项自动跳转下一题' : '完成输入后点击确认按钮'}
                </div>
            </div>
        </motion.div>
    );
}
