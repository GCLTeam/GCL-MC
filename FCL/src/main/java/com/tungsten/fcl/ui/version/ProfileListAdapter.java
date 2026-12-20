package com.tungsten.fcl.ui.version;

import android.animation.ObjectAnimator;
import com.tungsten.fcl.ui.UIManager;
import android.annotation.SuppressLint;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;

import androidx.constraintlayout.widget.ConstraintLayout;

import com.mio.util.AnimUtil;
import com.tungsten.fcl.R;
import com.tungsten.fcl.activity.MainActivity;
import com.tungsten.fcl.setting.Profile;
import com.tungsten.fcl.setting.Profiles;
import java.util.List;
import com.tungsten.fcllibrary.component.FCLAdapter;
import com.tungsten.fcllibrary.component.view.FCLImageButton;
import com.tungsten.fcllibrary.component.view.FCLTextView;

public class ProfileListAdapter extends FCLAdapter {

    private List<Profile> list;

    public ProfileListAdapter(Context context, List<Profile> list) {
        super(context);
        this.list = list;
    }

    static class ViewHolder {
        ConstraintLayout parent;
        FCLTextView name;
        FCLTextView path;
        FCLImageButton delete;
    }

    @Override
    public int getCount() {
        return list.size();
    }

    @Override
    public Object getItem(int i) {
        return list.get(i);
    }

    @SuppressLint("UseCompatLoadingForDrawables")
    @Override
    public View getView(int i, View view, ViewGroup viewGroup) {
        final ViewHolder viewHolder;
        if (view == null) {
            viewHolder = new ViewHolder();
            view = LayoutInflater.from(getContext()).inflate(R.layout.item_profile, null);
            viewHolder.parent = view.findViewById(R.id.parent);
            viewHolder.name = view.findViewById(R.id.name);
            viewHolder.path = view.findViewById(R.id.path);
            viewHolder.delete = view.findViewById(R.id.delete);
            view.setTag(viewHolder);
        } else {
            viewHolder = (ViewHolder) view.getTag();
        }
        Profile profile = list.get(i);
        boolean selected = profile == Profiles.getSelectedProfile();
        // GCL 1.3.0 深色玻璃胶囊：选中项淡蓝底 + 蓝描边，未选中半透明白描边
        int blue = com.tungsten.fcl.gclui.GclTheme.INSTANCE.blue(getContext());
        viewHolder.parent.setBackground(com.tungsten.fcl.gclui.GclTheme.INSTANCE.roundedStroke(
                selected ? com.tungsten.fcl.gclui.GclTheme.INSTANCE.withAlpha(blue, 0x2B)
                        : 0x14FFFFFF,
                selected ? com.tungsten.fcl.gclui.GclTheme.INSTANCE.withAlpha(blue, 0x80)
                        : 0x1FFFFFFF,
                com.tungsten.fcl.gclui.GclTheme.INSTANCE.dp(getContext(), 1),
                com.tungsten.fcl.gclui.GclTheme.INSTANCE.dp(getContext(), 16f)));
        viewHolder.name.setText(profile.getName());
        viewHolder.name.setTextColor(selected ? 0xFFFFFFFF : com.tungsten.fcl.gclui.GclTheme.INSTANCE.label(getContext()));
        viewHolder.name.setTypeface(selected ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
        viewHolder.path.setText(profile.getGameDir().getAbsolutePath());
        viewHolder.path.setTextColor(com.tungsten.fcl.gclui.GclTheme.INSTANCE.secondary(getContext()));
        viewHolder.path.setSelected(true);
        viewHolder.delete.setImageTintList(android.content.res.ColorStateList.valueOf(
                com.tungsten.fcl.gclui.GclTheme.INSTANCE.secondary(getContext())));
        viewHolder.parent.setOnClickListener(view1 -> {
            if (!MainActivity.getInstance().isVersionLoading()) {
                Profiles.setSelectedProfile(profile);
                notifyDataSetChanged();
            } else {
                playAnim(viewHolder.parent);
            }
        });
        viewHolder.delete.setOnClickListener(view1 -> {
            if (Profiles.getProfiles().size() == 1) {
                playAnim(viewHolder.parent);
                return;
            }
            Profiles.removeProfile(profile);
            ((VersionListPage) UIManager.getInstance().getVersionUI().getPage(0)).refreshProfile();
        });
        return view;
    }

    private void playAnim(View v) {
        ObjectAnimator animator = AnimUtil.playTranslationX(v, 700, 0f, 50f, -50f, 50f, -50f, 0f);
        animator.setInterpolator(new OvershootInterpolator());
        animator.start();
    }
}
