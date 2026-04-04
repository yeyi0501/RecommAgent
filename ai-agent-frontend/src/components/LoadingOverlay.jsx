import React from 'react';
import { motion } from 'framer-motion';
import { Loader2 } from 'lucide-react';

export default function LoadingOverlay({ message }) {
    return (
        <motion.div
            initial={{ opacity: 0, y: 20 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -20 }}
            className="text-center py-20 space-y-6"
        >
            <div className="relative">
                <div className="absolute inset-0 bg-amber-400/20 blur-xl rounded-full"></div>
                <Loader2 className="w-16 h-16 text-amber-500 animate-spin relative z-10" />
            </div>
            <p className="text-xl font-medium animate-pulse text-gray-600">{message}</p>
        </motion.div>
    );
}
