package org.autojs.autojs.core.plugin.center

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import org.autojs.autojs6.databinding.PluginCenterRecyclerViewItemBinding
import java.util.ArrayDeque

class PluginCenterItemAdapter(
    private val listener: Listener,
    // Download states of the rows, observed by each bound row (plugin-center T9). zh-CN: 各行的下载状态, 由绑定中的行各自观察 (plugin-center T9).
    private val downloads: PluginCenterRowDownloads = PluginCenterRowDownloads.NONE,
    // Rows that cannot install (the "Deferred plugins" page, plugin-center P23.2). zh-CN: 不能安装的行 ("暂缓的插件" 页面, plugin-center P23.2).
    private val lock: PluginCenterRowLock? = null,
    // The selection of the list (plugin-center P25), none on a page without one. zh-CN: 列表的选择 (plugin-center P25), 没有选择的页面不传入.
    private val selection: PluginCenterRowSelection? = null,
) : ListAdapter<PluginCenterItem, PluginCenterItemViewHolder>(DIFF_CALLBACK) {

    private val preloadedHolders = ArrayDeque<PluginCenterItemViewHolder>()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PluginCenterItemViewHolder {
        preloadedHolders.pollFirst()?.let { return it }
        val binding = PluginCenterRecyclerViewItemBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return PluginCenterItemViewHolder(binding, listener, downloads, lock, selection)
    }

    override fun onBindViewHolder(holder: PluginCenterItemViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    override fun onBindViewHolder(holder: PluginCenterItemViewHolder, position: Int, payloads: List<Any>) {
        if (payloads.isNotEmpty() && payloads.all { it === PAYLOAD_SELECTION }) holder.bindSelection() else holder.bind(getItem(position))
    }

    /**
     * The selection changed: the rows bind only their selection state (plugin-center P25).
     * zh-CN: 选择发生变化: 各行只绑定其选择状态 (plugin-center P25).
     */
    fun notifySelectionChanged() {
        if (itemCount > 0) notifyItemRangeChanged(0, itemCount, PAYLOAD_SELECTION)
    }

    override fun onViewRecycled(holder: PluginCenterItemViewHolder) {
        holder.recycle()
        super.onViewRecycled(holder)
    }

    fun items(): List<PluginCenterItem> = currentList

    fun offerPreloadedItemView(view: View) {
        check(view.parent == null) { "A preloaded Plugin Center row must be unattached" }
        preloadedHolders.addLast(
            PluginCenterItemViewHolder(
                PluginCenterRecyclerViewItemBinding.bind(view),
                listener,
                downloads,
                lock,
                selection,
            ),
        )
    }

    fun clearPreloadedItemViews() {
        preloadedHolders.clear()
    }

    /**
     * Dispatches incremental updates so background refreshes only touch rows whose
     * content actually changed, keeping the visible list calm.
     *
     * zh-CN: 以增量方式派发更新, 使后台刷新只影响内容真正变化的行, 保持列表视觉平稳.
     */
    fun updateData(
        newItems: List<PluginCenterItem>,
        onCommitted: (() -> Unit)? = null,
    ) {
        if (onCommitted == null) {
            submitList(newItems)
        } else {
            submitList(newItems, Runnable(onCommitted))
        }
    }

    /**
     * Row actions. [onInstall] is the button of a plugin that is not installed and [onUpdate] the update button of an
     * installed one; both act on the download state at tap time (plugin-center D7, [PluginCenterRowDownloadPolicy.actionOf]).
     * zh-CN: 行操作. [onInstall] 是未安装插件的按钮, [onUpdate] 是已安装插件的 "更新" 按钮; 二者都按点按时的下载状态执行
     * (plugin-center D7, [PluginCenterRowDownloadPolicy.actionOf]).
     */
    interface Listener {
        fun onInstall(item: PluginCenterItem)
        fun onToggleEnable(item: PluginCenterItem, enabled: Boolean)
        fun onUninstall(item: PluginCenterItem)
        fun onDetails(item: PluginCenterItem)
        fun onUpdate(item: PluginCenterItem)
        fun onSettings(item: PluginCenterItem)

        /**
         * The warning of a plugin whose enabling failed (a narrow cell, T104): shows what went wrong.
         * zh-CN: 启用失败的插件的警告图标 (窄单元格, T104): 显示失败原因.
         */
        fun onEnableFailure(item: PluginCenterItem) = onDetails(item)
    }

    internal companion object {
        /** The payload of a change of the selection only. zh-CN: 只有选择变化时的 payload. */
        val PAYLOAD_SELECTION = Any()

        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<PluginCenterItem>() {
            override fun areItemsTheSame(oldItem: PluginCenterItem, newItem: PluginCenterItem): Boolean =
                PluginCenterItemSemantics.areItemsTheSame(oldItem, newItem)

            override fun areContentsTheSame(oldItem: PluginCenterItem, newItem: PluginCenterItem): Boolean =
                PluginCenterItemSemantics.areContentsTheSame(oldItem, newItem)
        }
    }
}
