import React, { useState, useEffect, useRef, useCallback } from 'react';
import { motion, AnimatePresence } from 'framer-motion';
import { UserCircle, CheckCircle } from 'lucide-react';
import { API_BASE } from './api/config';
import { PRESET_QUESTIONS } from './data/questions';

import DashboardView from './views/DashboardView';
import ProfileView from './views/ProfileView';
import ProfileCandidateView from './views/ProfileCandidateView';
import WelcomeView from './views/WelcomeView';
import QuestionnaireView from './views/QuestionnaireView';
import RecommendView from './views/RecommendView';
import LoadingOverlay from './components/LoadingOverlay';
import AuthView from './views/AuthView';

export default function App() {
    const [view, setView] = useState('auth');
    const [user, setUser] = useState(null);
    const [loading, setLoading] = useState(false);
    const [loadingMsg, setLoadingMsg] = useState("");

    // 问卷状态
    const [currentIdx, setCurrentIdx] = useState(0);
    const [answers, setAnswers] = useState([]);

    // 画像状态
    const [userProfile, setUserProfile] = useState(null);
    const [viewingProfile, setViewingProfile] = useState(null);
    const [candidates, setCandidates] = useState([]);
    const [currentRound, setCurrentRound] = useState(1);

    // 搜索状态
    const [searchQuery, setSearchQuery] = useState('');
    const [searchType, setSearchType] = useState('COMMODITY');
    const [resultsCache, setResultsCache] = useState({ COMMODITY: [], VIDEO: [], KNOWLEDGE: [] });
    // 【新增】记录当前正在进行的任务ID，用于取消
    const [currentTaskId, setCurrentTaskId] = useState(null);

    // 系统状态
    const [dislikedItemsBatch, setDislikedItemsBatch] = useState([]);
    const [unreadCount, setUnreadCount] = useState(0);
    const [showToast] = useState(false);
    const [hasNewResults, setHasNewResults] = useState(false);
    const [historyVersion, setHistoryVersion] = useState(0);
    const [clarificationQuestion, setClarificationQuestion] = useState(null);

    const taskPollingRef = useRef(null);
    const lastClearTimeRef = useRef(0);
    const searchTypeRef = useRef(searchType);

    useEffect(() => {
        const token = localStorage.getItem('auth_token');
        const savedUser = {
            id: localStorage.getItem('user_id'),
            username: localStorage.getItem('username')
        };

        if (token && savedUser.id) {
            setUser(savedUser);
            checkUserProfile(savedUser.id, token);
        } else {
            setView('auth');
        }
    }, []);

    // 轮询未读消息
    useEffect(() => {
        if (!user) return;
        const interval = setInterval(() => {
            if (Date.now() - lastClearTimeRef.current < 3000) return;
            const token = localStorage.getItem('auth_token');
            if(token) {
                fetch(`${API_BASE}/user/unread-count?userId=${user.id}&_t=${Date.now()}`, {
                    headers: { 'Authorization': `Bearer ${token}` },
                    cache: 'no-store'
                })
                    .then(res => res.json())
                    .then(count => {
                        if (Date.now() - lastClearTimeRef.current > 3000) setUnreadCount(count);
                    })
                    .catch(() => {});
            }
        }, 5000);
        return () => clearInterval(interval);
    }, [user]);

    const handleClearUnread = useCallback(() => {
        setUnreadCount(0);
        lastClearTimeRef.current = Date.now();
    }, []);

    const checkUserProfile = async (uid, token, silent = false) => {
        if (!silent) {
            setLoading(true);
            setLoadingMsg("正在同步云端数据...");
        }
        try {
            // 1. 获取历史记录 (Candidates)
            const res = await fetch(`${API_BASE}/profile/history?userId=${uid}`, {
                headers: { 'Authorization': `Bearer ${token}` }
            });
            const allCandidates = await res.json();
            const sorted = allCandidates.sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt));
            const activeCandidate = sorted.find(c => c.hasSelected);

            if (activeCandidate) {
                // ============ 如果有激活画像，额外请求实时数据 ============
                let liveData = null;
                let liveSummary = activeCandidate.summary;

                try {
                    const liveRes = await fetch(`${API_BASE}/profile?userId=${uid}`, {
                        headers: { 'Authorization': `Bearer ${token}` }
                    });
                    if (liveRes.ok) {
                        const liveProfile = await liveRes.json();
                        // 修正：将整个对象赋值给 liveData，因为 UserProfile 实体包含 commonKeywords 等字段
                        liveData = liveProfile;

                        // 同步最新的 summary (如果有变化)
                        if (liveProfile.summary) {
                            liveSummary = liveProfile.summary;
                        }
                    }
                } catch (e) {
                    console.warn("Fetch live profile failed, fallback to candidate snapshot", e);
                }

                // 构造 Profile 对象，如果 liveData 存在，优先使用其中的数据
                const profileObj = {
                    userId: uid,
                    summary: liveSummary,
                    // 修正：这里传入完整的 liveData 对象，让 ProfileView 去解析其中的 xxxKeywords 字段
                    // 如果 liveData 失败，则传入 candidate 的静态 JSON
                    rawProfileData: liveData || JSON.parse(activeCandidate.keywordsJson || '{}'),

                    candidateId: activeCandidate.id,
                    isActive: true,
                    round: activeCandidate.round,
                    modelType: activeCandidate.modelType
                };

                setUserProfile(profileObj);

                if (!silent || (view === 'profile' && viewingProfile?.isActive)) {
                    setViewingProfile(profileObj);
                }

                if (!silent && view === 'auth') setView('profile');

            } else if (allCandidates.length > 0) {
                setUserProfile(null);
                setCandidates(allCandidates);
                // 修正：确保 currentRound 为历史最大轮次
                const maxRound = Math.max(...allCandidates.map(c => c.round || 1));
                setCurrentRound(maxRound);
                if (!silent) setView('selection');
            } else {
                setUserProfile(null);
                setCandidates([]);
                if (!silent) setView('welcome');
            }
        } catch (e) {
            console.error("Profile check failed", e);
            setUserProfile(null);
            if (!silent) setView('auth');
        } finally {
            if (!silent) setLoading(false);
        }
    };

    const handleLoginSuccess = (data) => {
        resetAllState();
        setUser({ id: data.userId, username: data.username });
        checkUserProfile(data.userId, data.token);
    };

    const handleLogout = () => {
        localStorage.clear();
        resetAllState();
        setView('auth');
    };

    const resetAllState = () => {
        setUser(null);
        setUserProfile(null);
        setViewingProfile(null);
        setCandidates([]);
        setCurrentIdx(0);
        setAnswers([]);
        setSearchQuery('');
        setResultsCache({ COMMODITY: [], VIDEO: [], KNOWLEDGE: [] });
        setUnreadCount(0);
        setDislikedItemsBatch([]);
        setHasNewResults(false);
        setClarificationQuestion(null);
        setCurrentTaskId(null);
        if (taskPollingRef.current) {
            clearInterval(taskPollingRef.current);
            taskPollingRef.current = null;
        }
    };

    // --- 问卷逻辑 ---
    const startQuiz = () => { setCurrentIdx(0); setAnswers([]); setView('quiz'); };
    const exitQuiz = () => { setCurrentIdx(0); setAnswers([]); setView('welcome'); };
    const handlePrevQuestion = () => {
        if (currentIdx > 0) { setCurrentIdx(currentIdx - 1); setAnswers(prev => prev.slice(0, -1)); }
    };
    const handleAnswer = (option) => {
        const newAnswers = [...answers, {
            questionId: PRESET_QUESTIONS[currentIdx].id,
            questionText: PRESET_QUESTIONS[currentIdx].text,
            selectedOption: option
        }];
        setAnswers(newAnswers);
        if (currentIdx < PRESET_QUESTIONS.length - 1) { setCurrentIdx(currentIdx + 1); }
        else { submitQuiz(newAnswers, 1, null); }
    };

    const submitQuiz = async (finalAnswers, round, dissatisfiedReason) => {
        setLoading(true);
        setLoadingMsg(round > 1 ? `AI 正在分析您的反馈，进行第 ${round} 轮画像优化...` : "AI 正在构建多维画像模型 (A/B Test)...");
        const token = localStorage.getItem('auth_token');
        try {
            const res = await fetch(`${API_BASE}/profile/generate`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json', 'Authorization': `Bearer ${token}` },
                body: JSON.stringify({ userId: user.id, answers: finalAnswers, round, dissatisfiedReason })
            });
            if (!res.ok) throw new Error("画像生成遇到问题，请重试");
            const newCandidates = await res.json();

            // 修正：将新生成的 candidates 追加到列表中，确保历史记录不丢失
            setCandidates(prev => round === 1 ? newCandidates : [...prev, ...newCandidates]);
            setCurrentRound(round);
            setView('selection');
        } catch(e) {
            alert("画像生成失败: " + e.message);
            if (round === 1) setView('welcome');
        } finally {
            setLoading(false);
        }
    };

    // 修正：处理不满意重新生成
    const handleRegenerateProfile = (reason) => {
        const nextRound = currentRound + 1;
        // 使用当前的答案 + 不满意原因 触发下一轮
        submitQuiz(answers, nextRound, reason);
    };

    const handleSelectCandidate = async (candidateId) => {
        setLoading(true);
        setLoadingMsg("正在激活数字孪生...");
        const token = localStorage.getItem('auth_token');
        try {
            const res = await fetch(`${API_BASE}/profile/select?userId=${user.id}&candidateId=${candidateId}`, {
                method: 'POST',
                headers: { 'Authorization': `Bearer ${token}` }
            });
            const finalProfile = await res.json();

            const newProfileObj = {
                userId: finalProfile.userId,
                summary: finalProfile.summary,
                rawProfileData: finalProfile, // 修正：直接传递整个 UserProfile 对象
                candidateId: candidateId,
                isActive: true
            };
            setUserProfile(newProfileObj);
            setViewingProfile(newProfileObj);
            setHistoryVersion(v => v + 1);
            setView('profile');
        } catch (e) {
            alert("激活失败: " + e.message);
        } finally {
            setLoading(false);
        }
    };

    const handleViewCandidateDetail = (candidate) => {
        const isActive = userProfile && userProfile.candidateId === candidate.id;
        setViewingProfile({
            userId: user.id,
            summary: candidate.summary,
            // 修正：查看历史候选人时，数据来自 keywordsJson 字符串
            rawProfileData: JSON.parse(candidate.keywordsJson || '{}'),
            candidateId: candidate.id,
            isActive: isActive,
            round: candidate.round,
            modelType: candidate.modelType
        });
        setView('profile');
    };

    // --- 搜索逻辑 ---
    const handleSearchTypeChange = (newType) => {
        setSearchType(newType);
        searchTypeRef.current = newType;
    };

    const handleRecommend = async (queryText = searchQuery, imageFile = null) => {
        if (!queryText && !imageFile) return;

        setView('recommend');
        setLoading(true);
        setLoadingMsg("Agent 集群正在协作 (多模态处理中)...");

        setDislikedItemsBatch([]);
        setClarificationQuestion(null);

        const token = localStorage.getItem('auth_token');

        try {
            const formData = new FormData();
            formData.append('userId', user.id);
            formData.append('type', searchTypeRef.current);
            if (queryText) formData.append('text', queryText);
            if (imageFile) formData.append('image', imageFile);

            const res = await fetch(`${API_BASE}/search`, {
                method: 'POST',
                headers: { 'Authorization': `Bearer ${token}` },
                body: formData
            });

            if (!res.ok) throw new Error("Search failed");

            const taskId = await res.text();
            setCurrentTaskId(taskId);
            startTaskPolling(taskId);

        } catch (e) {
            setLoading(false);
            console.error("Recommend Request Failed", e);
            alert("请求失败: " + e.message);
        }
    };

    const handleCancelSearch = async () => {
        if (!currentTaskId) return;
        const token = localStorage.getItem('auth_token');
        try {
            await fetch(`${API_BASE}/search/cancel?taskId=${currentTaskId}&userId=${user.id}`, {
                method: 'POST',
                headers: { 'Authorization': `Bearer ${token}` }
            });
        } catch (e) {
            console.error("Cancel failed", e);
        }
        stopTaskPolling();
        setLoading(false);
        setLoadingMsg("");
        setCurrentTaskId(null);
        setHistoryVersion(v => v + 1);
        alert("检索已终止");
    };

    const startTaskPolling = (taskId) => {
        if (taskPollingRef.current) clearInterval(taskPollingRef.current);
        checkTaskStatus(taskId);
        taskPollingRef.current = setInterval(() => {
            checkTaskStatus(taskId);
        }, 1500);
    };

    const checkTaskStatus = async (taskId) => {
        try {
            const token = localStorage.getItem('auth_token');
            const res = await fetch(`${API_BASE}/task/status?taskId=${taskId}&_t=${Date.now()}`, {
                headers: { 'Authorization': `Bearer ${token}` }
            });
            const result = await res.json();

            if (result.status === 'CANCELLED') {
                stopTaskPolling();
                setLoading(false);
                setCurrentTaskId(null);
                return;
            }

            if (result.status === 'PROCESSING' && typeof result.data === 'string') {
                setLoadingMsg(result.data);
            }

            if (result.status === 'COMPLETED') {
                stopTaskPolling();
                handleSearchResult({ items: result.data, searchType: searchType });
                setCurrentTaskId(null);
            } else if (result.status === 'NEEDS_CLARIFICATION') {
                stopTaskPolling();
                setClarificationQuestion(result.data || "请补充说明您的需求");
                setLoading(false);
                setCurrentTaskId(null);
            } else if (result.status === 'NO_RESULT') {
                stopTaskPolling();
                alert("未找到结果，请换个关键词试试");
                setLoading(false);
                setCurrentTaskId(null);
            } else if (result.status === 'ERROR') {
                stopTaskPolling();
                setLoading(false);
                setCurrentTaskId(null);
                alert("任务执行出错: " + result.data);
            }

        } catch (e) {
            console.error("Polling check failed", e);
        }
    };

    const stopTaskPolling = () => {
        if (taskPollingRef.current) {
            clearInterval(taskPollingRef.current);
            taskPollingRef.current = null;
        }
    };

    const handleSearchResult = (data) => {
        let finalType = searchTypeRef.current;
        if (data.items && data.items.length > 0) {
            const firstSource = data.items[0].source;
            if (firstSource === 'Bilibili') finalType = 'VIDEO';
            else if (firstSource === 'Dangdang') finalType = 'COMMODITY';
            else if (firstSource === 'Zhihu') finalType = 'KNOWLEDGE';
        }

        setResultsCache(prev => ({ ...prev, [finalType]: data.items || [] }));
        setSearchType(finalType);
        searchTypeRef.current = finalType;
        setView('recommend');
        setLoading(false);
        setClarificationQuestion(null);
        setHasNewResults(true);
        setTimeout(() => setHasNewResults(false), 5000);
        setHistoryVersion(v => v + 1);
    };

    const handleFeedback = (item, type) => {
        if (type === 'dislike') {
            const newBatch = [...dislikedItemsBatch, item];
            setDislikedItemsBatch(newBatch);
            sendFeedback([], [item]);
        } else {
            sendFeedback([item], []);
        }
        setTimeout(() => {
            if (user) {
                checkUserProfile(user.id, localStorage.getItem('auth_token'), true);
            }
        }, 2000);
    };

    const sendFeedback = async (liked, disliked) => {
        const token = localStorage.getItem('auth_token');
        try {
            await fetch(`${API_BASE}/feedback`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json', 'Authorization': `Bearer ${token}` },
                body: JSON.stringify({ userId: user.id, likedItems: liked, dislikedItems: disliked })
            });
        } catch (e) {}
    };

    return (
        <div className="min-h-screen bg-[#FFFDF7] text-gray-800 font-sans selection:bg-amber-200/50">
            {user && view !== 'auth' && (
                <div className="fixed top-0 left-0 right-0 z-50 px-6 py-4 flex justify-between items-center bg-white/80 backdrop-blur-md border-b border-gray-200 shadow-sm">
                    <span className="font-bold text-lg tracking-tight bg-gradient-to-r from-amber-500 to-yellow-500 bg-clip-text text-transparent">
                        AI AGENT SYSTEM <span className="text-xs text-gray-400 font-normal">v4.3</span>
                    </span>
                    <div className="flex items-center gap-4">
                        <button onClick={() => setView('dashboard')} className="flex items-center gap-2 text-sm text-gray-500 hover:text-gray-900 transition-colors">
                            <UserCircle className="w-5 h-5" />
                            <span className="font-medium">{user.username}</span>
                            {unreadCount > 0 && (
                                <span className="bg-red-500 text-white text-[10px] px-1.5 rounded-full animate-pulse">{unreadCount}</span>
                            )}
                        </button>
                        <div className="h-4 w-px bg-gray-200" />
                        <button onClick={handleLogout} className="text-xs text-red-400 hover:text-red-500">退出</button>
                    </div>
                </div>
            )}

            <AnimatePresence>
                {showToast && (
                    <motion.div initial={{ y: -50, opacity: 0 }} animate={{ y: 0, opacity: 1 }} exit={{ y: -50, opacity: 0 }} className="fixed top-24 left-1/2 -translate-x-1/2 z-[60] bg-green-50 border border-green-200 text-green-600 px-6 py-3 rounded-full backdrop-blur-md flex items-center gap-2">
                        <CheckCircle className="w-4 h-4" /> <span>任务已提交后台处理</span>
                    </motion.div>
                )}
            </AnimatePresence>

            <main className="relative z-10 w-full max-w-7xl mx-auto px-6 py-28 min-h-screen flex flex-col justify-center">
                <AnimatePresence mode="wait">
                    {view === 'auth' && <AuthView key="auth" onLoginSuccess={handleLoginSuccess} />}

                    {view === 'welcome' && (
                        <WelcomeView
                            key="welcome"
                            onStart={startQuiz}
                            hasProfile={!!userProfile}
                            onBackToRecommend={() => setView('recommend')}
                        />
                    )}

                    {view === 'quiz' && !loading && (
                        <QuestionnaireView
                            key="quiz"
                            questions={PRESET_QUESTIONS}
                            currentIdx={currentIdx}
                            onAnswer={handleAnswer}
                            onPrev={handlePrevQuestion}
                            onExit={exitQuiz}
                        />
                    )}

                    {view === 'selection' && (
                        <ProfileCandidateView
                            key="selection"
                            candidates={candidates}
                            currentRound={currentRound}
                            onSelect={handleSelectCandidate}
                            onRegenerate={handleRegenerateProfile} // 修正：传递重生成回调
                        />
                    )}

                    {view === 'profile' && viewingProfile && (
                        <ProfileView
                            key="profile"
                            userProfile={viewingProfile}
                            onStartRecommend={() => setView('recommend')}
                            onSwitchToThis={() => handleSelectCandidate(viewingProfile.candidateId)}
                        />
                    )}

                    {view === 'recommend' && (
                        <RecommendView
                            key="recommend"
                            searchType={searchType}
                            handleSearchTypeChange={handleSearchTypeChange}
                            searchQuery={searchQuery}
                            setSearchQuery={setSearchQuery}
                            handleRecommend={handleRecommend}
                            loading={loading}
                            results={resultsCache[searchType] || []}
                            onBack={() => setView('welcome')}
                            onFeedback={handleFeedback}
                            hasNewResults={hasNewResults}
                            clarificationQuestion={clarificationQuestion}
                            onCancel={handleCancelSearch}
                        />
                    )}

                    {view === 'dashboard' && (
                        <DashboardView
                            key="dashboard"
                            currentUserProfileId={userProfile?.candidateId}
                            onGoToQuiz={startQuiz}
                            onGoToRecommend={() => setView('recommend')}
                            onViewProfile={handleViewCandidateDetail}
                            onSwitchProfile={handleSelectCandidate}
                            onViewSearch={(s) => {
                                setSearchQuery(s.query);
                                setSearchType(s.searchType);
                                try {
                                    setResultsCache(prev => ({...prev, [s.searchType]: JSON.parse(s.resultJson || '[]')}));
                                } catch(e){}
                                setView('recommend');
                            }}
                            onClearUnread={handleClearUnread}
                            historyVersion={historyVersion}
                        />
                    )}

                    {loading && view !== 'auth' && <LoadingOverlay key="loading" message={loadingMsg} />}
                </AnimatePresence>
            </main>
        </div>
    );
}