package com.mio.skin

/**
 * 坐姿动画（GV1.0.2 六动作之一「坐下」，对齐 skinview3d 语义）：
 * 双腿前伸 90° 平放、双臂自然前垂、整体下坐 12 像素贴住地面，披风轻垂。
 * 画面为静止坐姿（不随时间摆动），模型在画面中位于下半部，头部仍完整可见。
 */
class SitAnimation : PlayerAnimation() {

    /** 整体下坐 12 像素后模型占 [-28, 4]，取景中心跟着下移 12，坐姿完整居中不裁腿 */
    override val cameraTargetY = -12f

    override fun animate(player: PlayerModel, delta: Float) {
        // 双腿绕髋关节向前平伸（负角 → 腿的向下向量转向 +Z 正面）
        player.leftLeg.rotationX = -PI / 2f
        player.rightLeg.rotationX = -PI / 2f

        // 双臂略向前垂，贴身不穿模
        player.leftArm.rotationX = -0.28f
        player.rightArm.rotationX = -0.28f
        player.leftArm.rotationZ = 0.06f
        player.rightArm.rotationZ = -0.06f

        // 整体下坐：脚底原本 -16，坐下后躯干底面落到地面
        player.rootY = -12f

        // 披风自然垂在身后
        player.cape.rotationX = PI * 0.04f
    }
}
