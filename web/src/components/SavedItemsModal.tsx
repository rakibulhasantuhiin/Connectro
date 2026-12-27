import React, { useMemo, useState } from 'react';
import {
  Bookmark,
  Copy,
  ExternalLink,
  FileText,
  Image as ImageIcon,
  MessageSquare,
  Mic,
  Search,
  Trash2,
  X
} from 'lucide-react';
import { removeSavedMessage } from '../services/feedService';
import { type SavedMessage, formatDurationMs, formatTimestamp } from '../types/models';

const SAVED_FILTERS: ReadonlyArray<{ id: string; label: string }> = [
  { id: 'ALL', label: 'All' },
  { id: 'POST', label: 'Posts' },
  { id: 'TEXT', label: 'Messages' },
  { id: 'IMAGE', label: 'Photos & Media' },
  { id: 'VOICE', label: 'Voice' },
  { id: 'FILE', label: 'Files' }
];

function resolveSrc(raw?: string): string {
  if (!raw) return '';
  if (raw.startsWith('http://') || raw.startsWith('https://') || raw.startsWith('data:')) return raw;
  return `data:image/jpeg;base64,${raw}`;
}

export const SavedItemsModal: React.FC<{
  items: SavedMessage[];
  onClose: () => void;
  onOpenChat: (chatId: string) => void;
  onOpenPost: (postId: string) => void;
}> = ({ items, onClose, onOpenChat, onOpenPost }) => {
  const [filter, setFilter] = useState('ALL');
  const [queryText, setQueryText] = useState('');
  const [copiedId, setCopiedId] = useState<string | null>(null);

  const visible = useMemo(() => {
    const q = queryText.trim().toLowerCase();
    return items.filter((item) => {
      const matchFilter =
        filter === 'ALL'
          ? true
          : filter === 'IMAGE'
          ? item.type === 'IMAGE' || item.type === 'VIDEO'
          : item.type === filter;
      if (!matchFilter) return false;
      if (!q) return true;
      return (
        (item.text || '').toLowerCase().includes(q) ||
        (item.senderName || '').toLowerCase().includes(q) ||
        (item.chatTitle || '').toLowerCase().includes(q) ||
        (item.fileName || '').toLowerCase().includes(q)
      );
    });
  }, [items, filter, queryText]);

  const handleCopy = (item: SavedMessage) => {
    if (!item.text) return;
    navigator.clipboard?.writeText(item.text).catch(() => {});
    setCopiedId(item.id);
    window.setTimeout(() => setCopiedId((cur) => (cur === item.id ? null : cur)), 1500);
  };

  return (
    <div
      className="fixed inset-0 z-50 bg-black/55 backdrop-blur-sm flex items-stretch sm:items-center justify-center sm:p-4 animate-liquid-fade"
      onClick={onClose}
    >
      <div
        className="w-full sm:max-w-2xl sm:max-h-[90vh] flex flex-col bg-[var(--bg-app)] sm:rounded-3xl sm:border border-[var(--border-subtle)] shadow-2xl overflow-hidden animate-liquid-pop"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Header */}
        <div className="px-4 py-3 flex items-center justify-between gap-2 liquid-glass-strong border-b border-[var(--border-subtle)] shrink-0">
          <div className="flex items-center gap-2.5 min-w-0">
            <div className="w-9 h-9 rounded-full bg-[#1E6FFF]/14 text-[#1E6FFF] flex items-center justify-center shrink-0">
              <Bookmark size={18} />
            </div>
            <div className="min-w-0">
              <h2 className="font-bold text-base leading-tight">Saved</h2>
              <p className="text-[11px] text-[var(--text-secondary)]">Posts, messages, media &amp; files</p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close saved items"
            className="w-9 h-9 rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer"
          >
            <X size={18} />
          </button>
        </div>

        {/* Search + Filter Chips */}
        <div className="px-4 pt-3 pb-2 space-y-2.5 border-b border-[var(--border-subtle)]/60 shrink-0">
          <div className="relative">
            <Search size={15} className="absolute left-3.5 top-1/2 -translate-y-1/2 text-[var(--text-secondary)]" />
            <input
              type="text"
              value={queryText}
              onChange={(e) => setQueryText(e.target.value)}
              placeholder="Search saved posts, messages, or files..."
              className="w-full pl-9 pr-4 py-2 rounded-full bg-[var(--bg-surface-variant)]/70 text-sm focus:outline-none focus:ring-2 focus:ring-[#1E6FFF]"
            />
          </div>

          <div className="flex items-center gap-1.5 overflow-x-auto no-scrollbar pb-0.5">
            {SAVED_FILTERS.map((f) => (
              <button
                key={f.id}
                type="button"
                onClick={() => setFilter(f.id)}
                className={`px-3 py-1.5 rounded-full text-xs font-semibold shrink-0 cursor-pointer transition ${
                  filter === f.id
                    ? 'bg-[#1E6FFF] text-white'
                    : 'bg-[var(--bg-surface-variant)] text-[var(--text-secondary)] hover:text-[var(--text-primary)]'
                }`}
              >
                {f.label}
              </button>
            ))}
          </div>
        </div>

        {/* Saved List */}
        <div className="flex-1 overflow-y-auto p-3.5 space-y-2.5">
          {visible.length === 0 ? (
            <div className="py-14 text-center space-y-2">
              <Bookmark size={34} className="mx-auto text-[var(--text-secondary)]/50" />
              <div className="font-bold text-sm">No saved items yet</div>
              <p className="text-xs text-[var(--text-secondary)]">
                Bookmark posts from Home or important chat messages to keep them here.
              </p>
            </div>
          ) : (
            visible.map((item) => {
              const isPost = item.type === 'POST' || item.chatType === 'FEED';
              const mediaSrc = resolveSrc(item.mediaData);
              return (
                <div
                  key={item.id}
                  className="p-3.5 rounded-2xl bg-white/95 dark:bg-[#11192B]/90 border border-slate-900/10 dark:border-white/10 space-y-2.5"
                >
                  <div className="flex items-center justify-between gap-2 text-xs">
                    <div className="flex items-center gap-2 min-w-0">
                      <span
                        className={`px-2 py-0.5 rounded-full text-[10px] font-bold shrink-0 ${
                          isPost
                            ? 'bg-[#1E6FFF]/14 text-[#1E6FFF]'
                            : 'bg-emerald-500/14 text-emerald-600 dark:text-emerald-300'
                        }`}
                      >
                        {isPost ? 'Saved Post' : item.chatTitle || item.type}
                      </span>
                      <span className="text-[var(--text-secondary)] truncate">
                        by {item.senderName}
                      </span>
                    </div>
                    <span className="text-[11px] text-[var(--text-secondary)] shrink-0">
                      {formatTimestamp(item.savedAt)}
                    </span>
                  </div>

                  {/* Body preview */}
                  {mediaSrc && (item.type === 'POST' || item.type === 'IMAGE') && (
                    <img
                      src={mediaSrc}
                      alt={item.text || 'Saved media'}
                      onClick={() => (isPost ? (onClose(), onOpenPost(item.messageId)) : undefined)}
                      className={`w-full max-h-56 object-cover rounded-xl ${isPost ? 'cursor-pointer' : ''}`}
                    />
                  )}

                  {item.type === 'VOICE' && (
                    <div className="flex items-center gap-2 p-2.5 rounded-xl bg-[var(--bg-surface-variant)]/70 text-xs font-semibold">
                      <Mic size={16} className="text-[#1E6FFF]" />
                      <span>Voice message • {formatDurationMs(item.audioDurationMs || 0)}</span>
                    </div>
                  )}

                  {item.type === 'FILE' && (
                    <div className="flex items-center gap-2 p-2.5 rounded-xl bg-[var(--bg-surface-variant)]/70 text-xs font-semibold">
                      <FileText size={16} className="text-[#1E6FFF]" />
                      <span className="truncate">{item.fileName || item.text || 'Attachment'}</span>
                    </div>
                  )}

                  {item.text && item.type !== 'VOICE' && item.type !== 'FILE' && (
                    <p className="text-sm leading-relaxed whitespace-pre-wrap break-words line-clamp-5">
                      {item.text}
                    </p>
                  )}

                  {!mediaSrc && !item.text && item.type === 'IMAGE' && (
                    <div className="flex items-center gap-2 text-xs text-[var(--text-secondary)]">
                      <ImageIcon size={15} />
                      <span>Photo</span>
                    </div>
                  )}

                  {/* Actions */}
                  <div className="pt-1 flex items-center justify-end gap-1.5 border-t border-slate-900/5 dark:border-white/5">
                    {item.text && (
                      <button
                        type="button"
                        onClick={() => handleCopy(item)}
                        className="px-2.5 py-1.5 rounded-xl text-xs font-semibold hover:bg-[var(--bg-surface-variant)] inline-flex items-center gap-1 cursor-pointer"
                      >
                        <Copy size={13} />
                        <span>{copiedId === item.id ? 'Copied' : 'Copy'}</span>
                      </button>
                    )}
                    {isPost ? (
                      <button
                        type="button"
                        onClick={() => {
                          onClose();
                          onOpenPost(item.messageId);
                        }}
                        className="px-2.5 py-1.5 rounded-xl text-xs font-semibold text-[#1E6FFF] hover:bg-[#1E6FFF]/10 inline-flex items-center gap-1 cursor-pointer"
                      >
                        <ExternalLink size={13} />
                        <span>Open Post</span>
                      </button>
                    ) : (
                      item.chatId && (
                        <button
                          type="button"
                          onClick={() => {
                            onClose();
                            onOpenChat(item.chatId);
                          }}
                          className="px-2.5 py-1.5 rounded-xl text-xs font-semibold text-[#1E6FFF] hover:bg-[#1E6FFF]/10 inline-flex items-center gap-1 cursor-pointer"
                        >
                          <MessageSquare size={13} />
                          <span>Open Chat</span>
                        </button>
                      )
                    )}
                    <button
                      type="button"
                      onClick={() => void removeSavedMessage(item.id)}
                      aria-label="Remove bookmark"
                      className="px-2.5 py-1.5 rounded-xl text-xs font-semibold text-red-500 hover:bg-red-500/10 inline-flex items-center gap-1 cursor-pointer"
                    >
                      <Trash2 size={13} />
                      <span>Remove</span>
                    </button>
                  </div>
                </div>
              );
            })
          )}
        </div>
      </div>
    </div>
  );
};
