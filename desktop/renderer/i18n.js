'use strict';
// 界面多语言（U5 修复：语言下拉真正接线）。key → [zh_CN, zh_TW, en_US]
window.GCL_I18N = {
  'tab.game': ['游戏', '遊戲', 'Play'],
  'tab.versions': ['版本', '版本', 'Versions'],
  'tab.sites': ['下载', '下載', 'Downloads'],
  'tab.me': ['我的', '我的', 'Me'],
  'btn.launch': ['启动游戏', '啟動遊戲', 'Launch'],
  'btn.install': ['安装', '安裝', 'Install'],
  'btn.delete': ['删除', '刪除', 'Delete'],
  'btn.details': ['详情', '詳情', 'Details'],
  'btn.openDir': ['打开目录', '開啟目錄', 'Open folder'],
  'btn.save': ['保存', '儲存', 'Save'],
  'btn.cancel': ['取消', '取消', 'Cancel'],
  'btn.undo': ['撤销', '復原', 'Undo'],
  'btn.redo': ['重做', '重做', 'Redo'],
  'btn.import': ['导入', '匯入', 'Import'],
  'btn.export': ['导出配置', '匯出設定', 'Export config'],
  'btn.importCfg': ['导入配置', '匯入設定', 'Import config'],
  'btn.detect': ['重新检测', '重新偵測', 'Rescan'],
  'btn.apply': ['应用', '套用', 'Apply'],
  'title.game': ['游戏', '遊戲', 'Play'],
  'title.versions': ['版本', '版本', 'Versions'],
  'title.sites': ['下载', '下載', 'Downloads'],
  'title.me': ['我的', '我的', 'Me'],
  'label.version': ['当前版本', '目前版本', 'Version'],
  'label.memory': ['内存（MB）', '記憶體（MB）', 'Memory (MB)'],
  'label.java': ['Java 运行时', 'Java 執行環境', 'Java runtime'],
  'label.gameDir': ['游戏目录', '遊戲目錄', 'Game folder'],
  'label.player': ['玩家名', '玩家名稱', 'Player name'],
  'label.launchState': ['启动状态', '啟動狀態', 'Launch state'],
  'label.jvmArgs': ['JVM 参数', 'JVM 參數', 'JVM arguments'],
  'label.source': ['下载源', '下載來源', 'Download source'],
  'label.isolation': ['版本隔离', '版本隔離', 'Version isolation'],
  'label.language': ['语言', '語言', 'Language'],
  'msg.noVersions': ['游戏目录里没有已安装的版本，请去「版本」页安装或改游戏目录', '遊戲目錄沒有已安裝的版本，請到「版本」頁安裝或改遊戲目錄', 'No installed versions found — install one or change the game folder'],
  'msg.chooseJava': ['没有检测到 Java，请在「我的」页手动填写 java 路径', '沒有偵測到 Java，請在「我的」頁手動填寫 java 路徑', 'No Java found — set the java path under Me'],
  'msg.chooseVersion': ['请先选择版本', '請先選擇版本', 'Choose a version first'],
  'msg.launched': ['已启动，PID', '已啟動，PID', 'Launched, PID'],
  'msg.launchFailed': ['启动失败', '啟動失敗', 'Launch failed'],
  'msg.exited': ['游戏已退出，退出码', '遊戲已退出，結束代碼', 'Game exited, code'],
  'msg.saved': ['已保存', '已儲存', 'Saved'],
  'msg.safeMode': ['上次异常退出，本次已启用安全模式（附加 -Dgcl.safeMode=true）', '上次異常退出，本次已啟用安全模式', 'Previous launch crashed — safe mode enabled'],
};
window.gclT = function (key) {
  const lang = (window.__gclLang || 'zh_CN');
  const idx = lang === 'zh_TW' ? 1 : lang === 'en_US' ? 2 : 0;
  const row = window.GCL_I18N[key];
  return row ? row[idx] : key;
};