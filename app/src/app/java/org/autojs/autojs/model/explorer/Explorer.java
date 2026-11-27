package org.autojs.autojs.model.explorer;

import static org.autojs.autojs.model.explorer.ExplorerChangeEvent.CHANGE;
import static org.autojs.autojs.model.explorer.ExplorerChangeEvent.CHILDREN_CHANGE;
import static org.autojs.autojs.model.explorer.ExplorerChangeEvent.CREATE;
import static org.autojs.autojs.model.explorer.ExplorerChangeEvent.REMOVE;

import android.util.LruCache;

import androidx.annotation.Nullable;

import org.autojs.autojs.pio.PFile;
import org.greenrobot.eventbus.EventBus;

import io.reactivex.Single;
import io.reactivex.android.schedulers.AndroidSchedulers;

public class Explorer {

    private final ExplorerProvider mExplorerProvider;
    private final EventBus mEventBus;
    @Nullable
    private final LruCache<String, ExplorerPage> mExplorerPageLruCache;

    public Explorer(ExplorerProvider explorerProvider, int cacheSize, EventBus eventBus) {
        mExplorerPageLruCache = cacheSize <= 0 ? null : new LruCache<>(cacheSize);
        mExplorerProvider = explorerProvider;
        mEventBus = eventBus;
    }

    public Explorer(ExplorerProvider explorerProvider, int cacheSize) {
        this(explorerProvider, cacheSize, EventBus.getDefault());
    }

    public ExplorerProvider getProvider() {
        return mExplorerProvider;
    }

    public void notifyChildrenChanged(ExplorerPage page) {
        clearCache(page);
        mEventBus.post(new ExplorerChangeEvent(page, CHILDREN_CHANGE, null));
    }

    public void notifyItemChanged(ExplorerItem oldItem, ExplorerItem newItem) {
        ExplorerPage parent = getParent(oldItem);
        ExplorerPage cachedParent = getFromCache(parent);
        if (cachedParent != null) {
            cachedParent.updateChild(oldItem, newItem);
        }
        mEventBus.post(new ExplorerChangeEvent(parent, CHANGE, oldItem, newItem));
    }

    private ExplorerPage getFromCache(ExplorerPage parent) {
        if (mExplorerPageLruCache == null || parent == null) {
            return null;
        }
        return mExplorerPageLruCache.get(parent.getPath());
    }

    private ExplorerPage getParentFromCache(ExplorerItem item) {
        return getFromCache(getParent(item));
    }

    public void notifyItemRemoved(ExplorerItem item) {
        ExplorerPage parent = getParent(item);
        ExplorerPage cachedParent = getFromCache(parent);
        if (cachedParent != null) {
            cachedParent.removeChild(item);
        }
        mEventBus.post(new ExplorerChangeEvent(parent, REMOVE, item));
    }

    private ExplorerPage getParent(ExplorerItem item) {
        ExplorerPage parent = item.getParent();
        if (parent == null) {
            if (item instanceof ExplorerFileItem) {
                PFile parentFile = ((ExplorerFileItem) item).getFile().getParentFile();
                return new ExplorerDirPage(parentFile, null);
            }
            return null;
        }
        return parent;
    }

    public void notifyItemCreated(ExplorerItem item) {
        ExplorerPage parent = getParent(item);
        ExplorerPage cachedParent = getFromCache(parent);
        if (cachedParent != null) {
            // A copy or move that replaced an item creates it again; the cached page keeps one entry per path
            // (docs/multi-column/ROADMAP.md T55).
            // zh-CN: 覆盖已有条目的复制或移动会再次创建它; 缓存的页面每个路径只保留一项 (docs/multi-column/ROADMAP.md T55).
            cachedParent.removeChild(item);
            cachedParent.addChild(item);
        }
        mEventBus.post(new ExplorerChangeEvent(parent, CREATE, item, item));
    }

    public void refreshAll() {
        invalidateCache();
        mEventBus.post(ExplorerChangeEvent.EVENT_ALL);
    }

    public void invalidateCache() {
        if (mExplorerPageLruCache != null) {
            mExplorerPageLruCache.evictAll();
        }
    }

    public Single<ExplorerPage> fetchChildren(ExplorerPage page) {
        ExplorerPage cachedGroup = mExplorerPageLruCache == null ? null : mExplorerPageLruCache.get(page.getPath());
        if (cachedGroup != null) {
            page.copyChildren(cachedGroup);
            return Single.just(page);
        }
        return mExplorerProvider.getExplorerPage(page)
                .observeOn(AndroidSchedulers.mainThread())
                .map(g -> {
                    if (mExplorerPageLruCache != null) {
                        mExplorerPageLruCache.put(g.getPath(), g);
                    }
                    page.copyChildren(g);
                    return page;
                });
    }

    private void clearCache(ExplorerPage item) {
        if (mExplorerPageLruCache != null) {
            mExplorerPageLruCache.remove(item.getPath());
        }
    }

    public void registerChangeListener(Object subscriber) {
        if (!mEventBus.isRegistered(subscriber)) {
            mEventBus.register(subscriber);
        }
    }

    public void unregisterChangeListener(Object subscriber) {
        mEventBus.unregister(subscriber);
    }

}
