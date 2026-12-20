package com.tungsten.fcl.ui.version

import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import com.mio.ui.dialog.RendererOverrideDialog
import com.tungsten.fcl.R
import com.tungsten.fcl.databinding.PageVersionListBinding
import com.tungsten.fcl.gclui.GclSegmentedView
import com.tungsten.fcl.gclui.GclTheme
import com.tungsten.fcl.setting.Profiles
import com.tungsten.fcl.setting.Profiles.profiles
import com.tungsten.fcllibrary.component.ui.FCLPage
import com.tungsten.fcllibrary.component.ui.observeWhileAttached
import java.util.Locale

/**
 * 版本列表页（V6 深色玻璃）：只渲染 [VersionListViewModel] 的状态。
 * 顶部：大标题 + 搜索框 + 分段筛选（已安装 / Fabric / Forge / NeoForge）+ 档案胶囊 + 版本卡片列表。
 */
class VersionListPage(context: Context?, id: Int) :
    FCLPage(context, id, R.layout.page_version_list),
    View.OnClickListener {
    private lateinit var binding: PageVersionListBinding
    private var adapter: VersionListAdapter? = null
    private lateinit var children: List<VersionListItem>
    private var textWatcher: TextWatcher? = null
    private var searchWatcherAttached = false
    private var searchText = ""
    private var currentTab = 0

    /** 上次渲染的版本 id 集合：仅数据集变化（首次加载/安装/删除版本/切 Profile）时才滚动定位选中项 */
    private var lastEntryIds: Set<String>? = null
    private lateinit var viewModel: VersionListViewModel

    override fun onCreate() {
        super.onCreate()
        binding = PageVersionListBinding.bind(contentView)
        binding.refresh.setOnClickListener(this)
        binding.newProfile.setOnClickListener(this)
        binding.renderer.setOnClickListener(this)

        // 深色玻璃令牌
        val c = context ?: return
        binding.pageTitle.setTextColor(GclTheme.label(c))
        binding.countLabel.setTextColor(GclTheme.secondary(c))
        binding.empty.setTextColor(GclTheme.secondary(c))
        binding.search.setTextColor(GclTheme.label(c))
        binding.search.setHintTextColor(GclTheme.secondary(c))
        binding.layout.setPadding(0, 0, 0, 0)
        binding.layout.background = android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT)
        val iconTint = android.content.res.ColorStateList.valueOf(GclTheme.secondary(c))
        binding.refresh.imageTintList = iconTint
        binding.renderer.imageTintList = iconTint
        binding.newProfile.imageTintList = android.content.res.ColorStateList.valueOf(GclTheme.blue(c))
        binding.category.setLabels(
            listOf(
                c.getString(R.string.gcl_versions_installed),
                "Fabric", "Forge", "NeoForge"
            )
        )
        binding.category.listener = object : GclSegmentedView.Listener {
            override fun onSegmentSelected(index: Int) {
                currentTab = index
                applyFilter()
            }
        }
        binding.category.setSelectedIndex(0)

        viewModel = ViewModelProvider(getActivity()).get(VersionListViewModel::class.java)
        observeWhileAttached(viewModel.state) { render(it) }
        observeWhileAttached(Profiles.selectedVersion) { selected ->
            if (::children.isInitialized) {
                children.forEach { it.selectedProperty().set(it.version == selected) }
            }
            adapter?.updateSelection(selected)
        }

        refreshProfile()
        textWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
            }

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            }

            override fun afterTextChanged(s: Editable) {
                searchText = s.toString()
                applyFilter()
            }
        }
    }

    /** 应用当前搜索文本与分段筛选（0 已安装/全部，1 Fabric，2 Forge，3 NeoForge） */
    private fun applyFilter() {
        if (!::children.isInitialized) return
        var list = children
        if (searchText.isNotEmpty()) {
            val keyword = searchText.lowercase(Locale.getDefault())
            list = list.filter { it.version.lowercase(Locale.getDefault()).contains(keyword) }
        }
        list = when (currentTab) {
            1 -> list.filter { it.libraries.hasLoaderTag("Fabric") }
            2 -> list.filter { it.libraries.hasLoaderTag("Forge", excludeName = "NeoForge") }
            3 -> list.filter { it.libraries.hasLoaderTag("NeoForge") }
            else -> list
        }
        adapter?.updateVersionList(list)
        binding.empty.visibility = if (list.isEmpty() && children.isNotEmpty()) View.VISIBLE else View.GONE
    }

    private fun String.hasLoaderTag(name: String, excludeName: String? = null): Boolean =
        split(",").any { it.contains(":") && it.contains(name) && (excludeName == null || !it.contains(excludeName)) }

    private fun render(state: VersionListViewModel.UiState) {
        val profile = state.profile ?: return
        val c = context ?: return
        if (state.loading && state.entries.isEmpty()) {
            binding.layout.visibility = View.GONE
            binding.progress.visibility = View.VISIBLE
            binding.empty.visibility = View.GONE
            binding.refresh.isEnabled = false
            binding.countLabel.text = c.getString(R.string.gcl_versions_loading)
            return
        }
        children = state.entries.map {
            VersionListItem(profile, it.id, it.libraries, it.tag, it.newIcon(), it.modCount, it.id in state.pinned)
        }
        if (adapter == null) {
            adapter = VersionListAdapter(c, children)
            binding.layout.adapter = adapter
            binding.layout.layoutManager = LinearLayoutManager(c)
            binding.layout.itemAnimator = null
            adapter?.itemTouchHelper?.attachToRecyclerView(binding.layout)
        }
        binding.progress.visibility = View.GONE
        binding.empty.visibility = View.GONE
        binding.refresh.isEnabled = true
        binding.layout.visibility = View.VISIBLE
        binding.countLabel.text = c.getString(R.string.gcl_versions_installed_count, children.size)
        if (!searchWatcherAttached) {
            binding.search.addTextChangedListener(textWatcher)
            searchWatcherAttached = true
        }
        applyFilter()
        val selected = children.find { it.selectedProperty().get() }
        if (selected != null) {
            val entryIds = state.entries.map { it.id }.toSet()
            val entriesChanged = entryIds != lastEntryIds
            lastEntryIds = entryIds
            if (entriesChanged) {
                val index = children.indexOf(selected)
                val manager = binding.layout.layoutManager as? LinearLayoutManager
                if (manager == null || index !in manager.findFirstCompletelyVisibleItemPosition()..manager.findLastCompletelyVisibleItemPosition()) {
                    binding.layout.scrollToPosition(index)
                }
            }
        }
    }

    fun refreshProfile() {
        val c = context ?: return
        binding.profileList.removeAllViews()
        val adapter = ProfileListAdapter(c, profiles)
        for (i in 0 until adapter.count) {
            binding.profileList.addView(adapter.getView(i, null, binding.profileList))
        }
        binding.profileList.visibility = if (profiles.size <= 1) View.GONE else View.VISIBLE
    }

    override fun onClick(view: View?) {
        if (view === binding.refresh) {
            viewModel.forceRefresh()
        }
        if (view === binding.newProfile) {
            val dialog = AddProfileDialog(context)
            dialog.show()
        }
        if (view === binding.renderer) {
            RendererOverrideDialog(context).show()
        }
    }
}
