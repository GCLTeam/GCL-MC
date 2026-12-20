package com.tungsten.fcl.ui.account;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ListView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.tungsten.fcl.R;
import com.tungsten.fcl.setting.Accounts;
import com.tungsten.fclcore.task.Task;
import com.tungsten.fcllibrary.component.ui.FCLCommonUI;

import java.util.ArrayList;
import java.util.stream.Collectors;

public class AccountUI extends FCLCommonUI implements View.OnClickListener {

    private android.widget.LinearLayout addOfflineAccount;
    private android.widget.LinearLayout addMicrosoftAccount;
    private android.widget.LinearLayout addLoginServer;

    private RecyclerView recyclerView;
    private AccountListAdapter accountListAdapter;

    public AccountUI(Context context, int id) {
        super(context, id);
    }

    @Override
    public void onCreate() {
        super.onCreate();

        addOfflineAccount = findViewById(R.id.offline);
        addMicrosoftAccount = findViewById(R.id.microsoft);
        addLoginServer = findViewById(R.id.add_login_server);
        addOfflineAccount.setOnClickListener(this);
        addMicrosoftAccount.setOnClickListener(this);
        addLoginServer.setOnClickListener(this);

        recyclerView = findViewById(R.id.recycler_view);
        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));

        ListView serverListView = findViewById(R.id.server_list);
        serverListView.setAdapter(new ServerListAdapter(getContext()));

        style();
        // 首次创建即刷新账户列表（原 onStart 生命周期，页面随重建重新初始化）
        loadAccounts();
    }

    /** GCL 1.3.0 深色玻璃令牌：标题、说明、添加账号卡片与图标着色 */
    private void style() {
        try { styleInner(); } catch (Throwable ignored) { }
    }

    private void styleInner() {
        Context c = getContext();
        int label = com.tungsten.fcl.gclui.GclTheme.INSTANCE.label(c);
        int secondary = com.tungsten.fcl.gclui.GclTheme.INSTANCE.secondary(c);
        int blue = com.tungsten.fcl.gclui.GclTheme.INSTANCE.blue(c);
        ((android.widget.TextView) findViewById(R.id.account_title)).setTextColor(label);
        ((android.widget.TextView) findViewById(R.id.account_subtitle)).setTextColor(secondary);
        ((android.widget.TextView) findViewById(R.id.accounts_section)).setTextColor(secondary);
        android.widget.LinearLayout addCard = findViewById(R.id.add_card);
        addCard.setBackground(com.tungsten.fcl.gclui.GclTheme.INSTANCE.cardBg(c, 22f));
        ((android.widget.TextView) findViewById(R.id.label_offline)).setTextColor(label);
        ((android.widget.TextView) findViewById(R.id.label_microsoft)).setTextColor(label);
        android.content.res.ColorStateList blueTint = android.content.res.ColorStateList.valueOf(blue);
        tintIfImage(findViewById(R.id.icon_offline), blueTint);
        tintIfImage(findViewById(R.id.icon_microsoft), blueTint);
        tintIfImage(findViewById(R.id.icon_server), blueTint);
        tintChevrons(addCard, secondary);
        // add_login_server 行内文字
        View serverRow = findViewById(R.id.add_login_server);
        if (serverRow instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) serverRow;
            for (int i = 0; i < g.getChildCount(); i++) {
                View child = g.getChildAt(i);
                if (child instanceof android.widget.TextView) ((android.widget.TextView) child).setTextColor(label);
            }
        }
    }

    private void tintIfImage(View view, android.content.res.ColorStateList tint) {
        if (view instanceof android.widget.ImageView) ((android.widget.ImageView) view).setImageTintList(tint);
    }

    private void tintChevrons(View view, int color) {
        if (view instanceof android.widget.ImageView
                && !(view.getId() == R.id.icon_offline || view.getId() == R.id.icon_microsoft || view.getId() == R.id.icon_server)) {
            ((android.widget.ImageView) view).setImageTintList(android.content.res.ColorStateList.valueOf(color));
        }
        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) tintChevrons(g.getChildAt(i), color);
        }
    }

    public void loadAccounts() {
        ArrayList<AccountListItem> accountList = Accounts.getAccounts().stream()
                .map(account -> new AccountListItem(getContext(), account))
                .collect(Collectors.toCollection(ArrayList::new));
        if (accountListAdapter == null) {
            accountListAdapter = new AccountListAdapter(getContext(), accountList);
            recyclerView.setAdapter(accountListAdapter);
        } else {
            accountListAdapter.refresh(accountList);
        }
    }

    @Override
    public void onClick(View view) {
        if (view == addOfflineAccount) {
            CreateAccountDialog dialog = new CreateAccountDialog(getContext(), Accounts.FACTORY_OFFLINE);
            dialog.show();
        }
        if (view == addMicrosoftAccount) {
            CreateAccountDialog dialog = new CreateAccountDialog(getContext(), Accounts.FACTORY_MICROSOFT);
            dialog.show();
        }
        if (view == addLoginServer) {
            AddAuthlibInjectorServerDialog dialog = new AddAuthlibInjectorServerDialog(getContext());
            dialog.show();
        }
    }

}
