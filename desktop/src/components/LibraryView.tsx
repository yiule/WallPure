import { useState, useMemo } from "react";
import {
  FolderOpen,
  FileDown,
  FileUp,
  Plus,
  RefreshCw,
  Trash2,
  Folder,
  Lock,
  Globe,
  ArrowLeft,
  Loader2,
} from "lucide-react";
import { save, open } from "@tauri-apps/plugin-dialog";
import { api, proxyImageUrl } from "../lib/tauri";
import { MasonryGrid } from "./MasonryGrid";
import type {
  AppSettings,
  BookmarkEntry,
  CollectionDto,
  DownloadRecord,
  FollowedUser,
  MonitorInfo,
  WallpaperDto,
} from "../types";

interface LibraryViewProps {
  settings: AppSettings;
  monitors: MonitorInfo[];
  bookmarks: BookmarkEntry[];
  downloads: DownloadRecord[];
  followedUsers: FollowedUser[];
  bookmarkedIds: Set<string>;
  downloadedIds: Set<string>;
  onOpenLightbox: (list: WallpaperDto[], idx: number) => void;
  onToggleBookmark: (wp: WallpaperDto) => void;
  onDownload: (wp: WallpaperDto) => void;
  onQuickApply: (wp: WallpaperDto) => void;
  onApplyDirect: (wp: WallpaperDto, monitorId: string | null) => void;
  onCopyImage: (wp: WallpaperDto) => void;
  onCopyLink: (wp: WallpaperDto) => void;
  onRefreshBookmarks: () => void;
  onFollowedChange: (users: FollowedUser[]) => void;
  onToast: (msg: string) => void;
  onCardHoverEnter?: (wp: WallpaperDto) => void;
  onCardHoverLeave?: (wp: WallpaperDto) => void;
}

export function LibraryView({
  settings,
  monitors,
  bookmarks,
  downloads,
  followedUsers,
  bookmarkedIds,
  downloadedIds,
  onOpenLightbox,
  onToggleBookmark,
  onDownload,
  onQuickApply,
  onApplyDirect,
  onCopyImage,
  onCopyLink,
  onRefreshBookmarks,
  onFollowedChange,
  onToast,
  onCardHoverEnter,
  onCardHoverLeave,
}: LibraryViewProps) {
  const [tab, setTab] = useState<"bookmarks" | "collections" | "downloads">("bookmarks");
  const [search, setSearch] = useState("");
  const [folder, setFolder] = useState("全部");
  const [userInput, setUserInput] = useState("");
  const [collectionsMap, setCollectionsMap] = useState<Record<string, CollectionDto[]>>({});
  const [loadingUser, setLoadingUser] = useState<string | null>(null);
  const [activeCol, setActiveCol] = useState<{ username: string; col: CollectionDto } | null>(null);
  const [colItems, setColItems] = useState<WallpaperDto[]>([]);
  const [colPage, setColPage] = useState(1);
  const [colLastPage, setColLastPage] = useState(1);
  const [colLoading, setColLoading] = useState(false);

  const folders = useMemo(
    () => ["全部", ...Array.from(new Set(bookmarks.map((b) => b.folder))).sort()],
    [bookmarks]
  );

  const filteredBookmarks = useMemo(() => {
    const kw = search.trim().toLowerCase();
    return bookmarks
      .filter((b) => {
        if (folder !== "全部" && b.folder !== folder) return false;
        if (!kw) return true;
        return (
          b.wallpaper.id.toLowerCase().includes(kw) ||
          b.wallpaper.resolution.toLowerCase().includes(kw) ||
          b.folder.toLowerCase().includes(kw)
        );
      })
      .map((b) => b.wallpaper);
  }, [bookmarks, folder, search]);

  const handleExport = async () => {
    try {
      const target = await save({
        defaultPath: "wallpure-bookmarks.json",
        filters: [{ name: "JSON", extensions: ["json"] }],
      });
      if (!target) return;
      const count = await api.exportBookmarksToFile(target);
      onToast(`已导出 ${count} 条书签（与安卓端 JSON 互通）`);
    } catch (e) {
      onToast(`导出失败：${String(e)}`);
    }
  };

  const handleImport = async () => {
    try {
      const selected = await open({
        multiple: false,
        filters: [{ name: "JSON", extensions: ["json"] }],
      });
      if (typeof selected !== "string") return;
      const added = await api.importBookmarksFromFile(selected);
      onRefreshBookmarks();
      onToast(`已导入 ${added} 张新书签（自动忽略重复项）`);
    } catch (e) {
      onToast(`导入失败：${String(e)}`);
    }
  };

  const loadUserCols = async (username: string) => {
    setLoadingUser(username);
    try {
      const cols = await api.getUserCollections(username);
      setCollectionsMap((prev) => ({ ...prev, [username]: cols }));
    } catch (e) {
      onToast(`加载收藏夹失败：${String(e)}`);
    } finally {
      setLoadingUser(null);
    }
  };

  const openCollection = async (username: string, col: CollectionDto, page = 1) => {
    setActiveCol({ username, col });
    setColLoading(true);
    try {
      const res = await api.getCollectionWallpapers(username, col.id, page);
      setColItems((prev) => (page === 1 ? res.data : [...prev, ...res.data]));
      setColPage(res.meta.current_page);
      setColLastPage(res.meta.last_page);
    } catch (e) {
      onToast(`加载收藏夹壁纸失败：${String(e)}`);
    } finally {
      setColLoading(false);
    }
  };

  if (activeCol) {
    return (
      <div className="page-full">
        <div className="subview-header">
          <button className="ghost-btn" onClick={() => setActiveCol(null)}>
            <ArrowLeft size={15} />
            <span>返回</span>
          </button>
          <h2>
            {activeCol.col.label} <span className="muted">({activeCol.username})</span>
          </h2>
        </div>
        <MasonryGrid
          items={colItems}
          settings={settings}
          monitors={monitors}
          loading={colLoading && colItems.length === 0}
          loadingMore={colLoading && colItems.length > 0}
          hasMore={colPage < colLastPage}
          error={null}
          bookmarkedIds={bookmarkedIds}
          downloadedIds={downloadedIds}
          selectedIds={new Set()}
          onRetry={() => openCollection(activeCol.username, activeCol.col, 1)}
          onLoadMore={() => openCollection(activeCol.username, activeCol.col, colPage + 1)}
          onOpen={(_, idx) => onOpenLightbox(colItems, idx)}
          onToggleBookmark={onToggleBookmark}
          onDownload={onDownload}
          onQuickApply={onQuickApply}
          onApplyDirect={onApplyDirect}
          onCopyImage={onCopyImage}
          onCopyLink={onCopyLink}
          onToggleSelect={() => {}}
          onClearSelection={() => {}}
          onBatchBookmark={() => {}}
          onBatchDownload={() => {}}
          onCardHoverEnter={onCardHoverEnter}
          onCardHoverLeave={onCardHoverLeave}
        />
      </div>
    );
  }

  return (
    <div className="page-full">
      <div className="library-header">
        <div className="sort-tabs">
          <button
            className={`sort-tab ${tab === "bookmarks" ? "active" : ""}`}
            onClick={() => setTab("bookmarks")}
          >
            本地书签 ({bookmarks.length})
          </button>
          <button
            className={`sort-tab ${tab === "collections" ? "active" : ""}`}
            onClick={() => setTab("collections")}
          >
            在线收藏夹
          </button>
          <button
            className={`sort-tab ${tab === "downloads" ? "active" : ""}`}
            onClick={() => setTab("downloads")}
          >
            已下载 ({downloads.length})
          </button>
        </div>

        {tab === "bookmarks" && (
          <div className="header-tools">
            <input
              type="text"
              className="text-input compact"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="筛选 ID / 分辨率 / 分组"
            />
            <button className="ghost-btn" onClick={handleExport}>
              <FileUp size={14} />
              <span>导出 JSON</span>
            </button>
            <button className="ghost-btn" onClick={handleImport}>
              <FileDown size={14} />
              <span>导入 JSON</span>
            </button>
          </div>
        )}
      </div>

      {tab === "bookmarks" && (
        <>
          {folders.length > 2 && (
            <div className="folder-strip">
              {folders.map((f) => (
                <button
                  key={f}
                  className={`chip ${folder === f ? "active" : ""}`}
                  onClick={() => setFolder(f)}
                >
                  {f}
                </button>
              ))}
            </div>
          )}
          <MasonryGrid
            items={filteredBookmarks}
            settings={settings}
            monitors={monitors}
            loading={false}
            loadingMore={false}
            hasMore={false}
            error={null}
            bookmarkedIds={bookmarkedIds}
            downloadedIds={downloadedIds}
            selectedIds={new Set()}
            emptyText="还没有本地书签，在预览时按 S 或点击卡片收藏按钮添加"
            onRetry={() => {}}
            onLoadMore={() => {}}
            onOpen={(_, idx) => onOpenLightbox(filteredBookmarks, idx)}
            onToggleBookmark={onToggleBookmark}
            onDownload={onDownload}
            onQuickApply={onQuickApply}
            onApplyDirect={onApplyDirect}
            onCopyImage={onCopyImage}
            onCopyLink={onCopyLink}
            onToggleSelect={() => {}}
            onClearSelection={() => {}}
            onBatchBookmark={() => {}}
            onBatchDownload={() => {}}
            onCardHoverEnter={onCardHoverEnter}
            onCardHoverLeave={onCardHoverLeave}
          />
        </>
      )}

      {tab === "collections" && (
        <div className="panel-scroll">
          <form
            className="inline-add"
            onSubmit={async (e) => {
              e.preventDefault();
              const name = userInput.trim();
              if (!name) return;
              setUserInput("");
              const next = await api.addFollowedUser(name);
              onFollowedChange(next);
              loadUserCols(name);
            }}
          >
            <input
              type="text"
              className="text-input"
              value={userInput}
              onChange={(e) => setUserInput(e.target.value)}
              placeholder="输入 Wallhaven 用户名查看公开 / 私密收藏夹"
            />
            <button type="submit" className="primary-btn">
              <Plus size={15} />
              <span>添加并查看</span>
            </button>
          </form>

          <div className="collections-list">
            {followedUsers.map((u) => {
              const cols = collectionsMap[u.username];
              return (
                <div key={u.username} className="collection-panel">
                  <div className="collection-user-row">
                    <strong>{u.username}</strong>
                    <div className="row-actions">
                      <button
                        className="icon-btn"
                        onClick={() => loadUserCols(u.username)}
                        title="刷新"
                      >
                        {loadingUser === u.username ? (
                          <Loader2 size={14} className="spin" />
                        ) : (
                          <RefreshCw size={14} />
                        )}
                      </button>
                      <button
                        className="icon-btn"
                        onClick={async () => {
                          const next = await api.removeFollowedUser(u.username);
                          onFollowedChange(next);
                        }}
                        title="移除"
                      >
                        <Trash2 size={14} />
                      </button>
                    </div>
                  </div>
                  {!cols ? (
                    <p className="muted">点击刷新按钮加载收藏夹（私密收藏夹需配置 API Key）</p>
                  ) : cols.length === 0 ? (
                    <p className="muted">该用户暂无可见收藏夹</p>
                  ) : (
                    <div className="col-items">
                      {cols.map((c) => (
                        <button
                          key={c.id}
                          className="col-item"
                          onClick={() => openCollection(u.username, c, 1)}
                        >
                          <Folder size={14} />
                          <span className="col-label">{c.label}</span>
                          {c.public === 1 ? <Globe size={12} className="muted" /> : <Lock size={12} className="muted" />}
                          <span className="muted tabular">{c.count} 张</span>
                        </button>
                      ))}
                    </div>
                  )}
                </div>
              );
            })}
          </div>
        </div>
      )}

      {tab === "downloads" && (
        <div className="panel-scroll">
          {downloads.length === 0 ? (
            <div className="state-center">
              <p className="muted">还没有下载记录</p>
            </div>
          ) : (
            <div className="download-list">
              {downloads.map((d) => (
                <div key={d.id} className="download-row">
                  <img src={proxyImageUrl(d.thumbUrl)} alt={d.id} />
                  <div className="download-meta">
                    <strong>{d.fileName}</strong>
                    <span className="muted tabular">
                      {d.resolution} · {d.path}
                    </span>
                  </div>
                  <button
                    className="ghost-btn"
                    onClick={() =>
                      api.revealInExplorer(d.path).catch((e) => onToast(String(e)))
                    }
                  >
                    <FolderOpen size={14} />
                    <span>打开位置</span>
                  </button>
                </div>
              ))}
            </div>
          )}
        </div>
      )}
    </div>
  );
}
