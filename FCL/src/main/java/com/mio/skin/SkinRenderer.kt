package com.mio.skin

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES20
import android.opengl.GLUtils
import android.opengl.Matrix
import kotlin.math.abs
import kotlin.math.floor
import android.widget.Toast
import com.tungsten.fclcore.task.Schedulers
import com.tungsten.fclcore.util.skin.InvalidSkinException
import com.tungsten.fclcore.util.skin.NormalizedSkin
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.tan

/**
 * 皮肤 3D 渲染器（GLES 2.0，由 [SkinViewer] 的渲染线程驱动 onSurfaceCreated /
 * onSurfaceChanged / onDrawFrame）。模型与动画按 skinview3d 移植。
 *
 * 相机在 +Z 轴上对准原点：fov=50、zoom=0.9，
 * 距离 = 4.5 + 16.5/tan(fov/2)/zoom/scale（clamp 10~256），
 * scale 为手势缩放（等价旧版 0.7~2.0 的模型缩放）。
 * 纹理经 GLUtils.texImage2D 上传（预乘 alpha），混合 GL_ONE/GL_ONE_MINUS_SRC_ALPHA，
 * 片元 alpha<0.1 丢弃（等价旧版 glAlphaFunc）。
 * 3D 皮肤层开启时第二层由体素化网格（[SolidSkinLayer]，复刻 3D Skin Layers）呈现：
 * 全不透明像素立体化并施加方向光照（环境光 0.70 + 漫反射 0.42），半透明像素回落
 * 零厚度面片（第二遍关深度写绘制）；关闭时第二层整体回落原版面片。
 */
class SkinRenderer(context: Context) {

    private val appContext = context.applicationContext

    private val model = PlayerModel()

    /** 当前播放的动画（默认走路），切换时重置模型姿态与动画进度 */
    var animation: PlayerAnimation = WalkingAnimation()
        private set

    /** 第二层（overlay 网格与轮廓挤出）是否绘制 */
    var overlayEnabled: Boolean = true

    // 手势状态（UI 线程写、渲染线程读，单字段读写无需同步）
    private var scale = 1f
    private var rotationX = 0f
    private var rotationY = 0f

    /** 拖拽结束后的回正进行中（UI 线程置位，渲染线程消费） */
    @Volatile
    private var recentering = false

    // 渲染帧累计时间（秒），驱动点按压扁脉冲
    private var elapsed = 0f

    /** 点按压扁起始时刻（[elapsed] 秒），-1 表示无进行中的压扁 */
    private var squashStart = -1f

    /** 当前绑定的皮肤/披风位图，皮肤为归一化后的布局（surface 重建时 onSurfaceCreated 直接重上传） */
    var texture: Array<Bitmap?> = arrayOf(defaultSkin(), null)
        private set

    // 渲染线程状态
    private var program = 0
    private var positionLocation = 0
    private var texCoordLocation = 0
    private var normalLocation = 0
    private var mvpMatrixLocation = 0
    private var normalMatrixLocation = 0
    private var lightMixLocation = 0
    private var gridOnLocation = 0
    private var gridSizeLocation = 0

    /** 3D 绘画：在模型表面按贴图像素叠网格（贴图宽高为 [gridW]×[gridH] 个像素格） */
    @Volatile
    var gridEnabled: Boolean = false

    @Volatile
    var gridW: Float = 64f

    @Volatile
    var gridH: Float = 64f
    private var skinTextureId = 0
    private var capeTextureId = 0
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val pvMatrix = FloatArray(16)
    private val wrapperMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val solidMatrix = FloatArray(16)
    private val solidMvpMatrix = FloatArray(16)

    // UI 线程 → 渲染线程 的待处理纹理更新
    @Volatile
    private var pendingSkin: Bitmap? = null

    @Volatile
    private var pendingCape: Bitmap? = null

    @Volatile
    private var pendingSlim = true

    @Volatile
    private var pendingHasUpdate = false

    // ---- 3D 绘画：最近一帧的拾取快照（渲染线程写、UI 线程读）----
    class PickEntry(
        val matrix: FloatArray,
        val box: BoxMesh,
        val target: Int
    )

    class PickSnapshot(
        val invPv: FloatArray,
        val entries: List<PickEntry>
    )

    class PickHit(val target: Int, val x: Int, val y: Int)

    @Volatile
    var pickSnapshot: PickSnapshot? = null
        private set

    // ---- 3D 绘画：GL 拾取直读（离屏帧缓冲第二遍绘制，屏幕像素 → 贴图像素）----
    class PickRequest(val nx: Float, val ny: Float, val cb: (target: Int, x: Int, y: Int) -> Unit)

    @Volatile
    private var pendingPick: PickRequest? = null
    private var pickProgram = 0
    private var pickPosLoc = 0
    private var pickTexLoc = 0
    private var pickMvpLoc = 0
    private var pickTargetLoc = 0
    private var pickFbo = 0
    private var pickFboTex = 0
    private var pickFboDepth = 0
    private var pickFboW = 0
    private var pickFboH = 0
    private val pickMainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    /**
     * 请求一次拾取：下一个渲染帧把模型重画到离屏帧缓冲（颜色 = 贴图 UV + 目标），
     * 读回 (nx,ny) 处像素得到命中贴图像素；回调在主线程执行。与屏幕画面同一帧同一矩阵，无错位。
     */
    fun requestPick(nx: Float, ny: Float, cb: (target: Int, x: Int, y: Int) -> Unit) {
        pendingPick = PickRequest(nx, ny, cb)
    }

    /** 复位视角（3D 绘画「正视」用） */
    fun resetRotation() {
        recentering = false
        rotationX = 0f
        rotationY = 0f
    }

    private var snapEntries = ArrayList<PickEntry>()
    private var viewportW = 1
    private var viewportH = 1

    init {
        // 初始默认皮肤 alex 为 slim 布局，模型须与之匹配，否则手臂贴图采样到透明区域
        model.setSlim(true)
    }

    // ---- 对外 API（任意线程可调）----

    /**
     * 更新皮肤纹理，模型类型从皮肤图像自动检测。
     * [texture] 在归一化完成后由 [scheduleTextureUpdate] 同步更新，
     * surface 重建重上传时与渲染实际使用的纹理一致。
     */
    fun updateTexture(skin: Bitmap?, cape: Bitmap?) {
        scheduleTextureUpdate(skin, cape, null)
    }

    /**
     * 更新皮肤纹理并指定模型：[slim] 非空时覆盖图像自动检测，为空时从皮肤图像检测。
     */
    fun updateTexture(skin: Bitmap?, cape: Bitmap?, slim: Boolean?) {
        scheduleTextureUpdate(skin, cape, slim)
    }

    /**
     * 设置当前皮肤/披风位图并触发渲染更新（与 [updateTexture] 等价，保留旧 API 名）。
     */
    fun setTexture(skin: Bitmap?, cape: Bitmap?) = updateTexture(skin, cape)

    /** 单指拖动旋转，输入为像素增量（已除以屏幕密度）；拖拽期间取消回正 */
    fun rotateStep(dx: Float, dy: Float) {
        recentering = false
        if (abs(dx) >= 1f) {
            rotationY += ROTATE_STEP * dx
        }
        if (abs(dy) >= 1f) {
            rotationX += ROTATE_STEP * dy
        }
    }

    fun getScale(): Float = scale

    fun setScale(value: Float) {
        scale = value.coerceIn(MIN_SCALE, MAX_SCALE)
    }

    /** 拖拽结束，偏航与俯仰一起沿最短路径缓慢收敛回正面 */
    fun onDragEnd() {
        recentering = true
    }

    /** 点按压扁：模型 Y 向压缩、XZ 鼓出的弹簧脉冲 */
    fun squashTap() {
        squashStart = elapsed
    }

    /**
     * 切换动画并重置姿态与进度（语义同 skinview3d 的 viewer.animation setter）。
     */
    fun playAnimation(animation: PlayerAnimation) {
        this.animation = animation
        model.resetJoints()
    }

    // ---- 渲染线程回调（由 SkinViewer 驱动）----

    fun onSurfaceCreated() {
        // EGL context 是新建的：旧 context 的纹理/VBO id 均已失效，先归零再重建
        skinTextureId = 0
        capeTextureId = 0
        pickProgram = 0
        pickFbo = 0
        pickFboTex = 0
        pickFboDepth = 0
        pickFboW = 0
        pickFboH = 0
        model.resetGpuResources()
        program = buildProgram()
        pickProgram = buildPickProgram()
        pickPosLoc = GLES20.glGetAttribLocation(pickProgram, "aPosition")
        pickTexLoc = GLES20.glGetAttribLocation(pickProgram, "aTexCoord")
        pickMvpLoc = GLES20.glGetUniformLocation(pickProgram, "uMVPMatrix")
        pickTargetLoc = GLES20.glGetUniformLocation(pickProgram, "uTarget")
        positionLocation = GLES20.glGetAttribLocation(program, "aPosition")
        texCoordLocation = GLES20.glGetAttribLocation(program, "aTexCoord")
        normalLocation = GLES20.glGetAttribLocation(program, "aNormal")
        mvpMatrixLocation = GLES20.glGetUniformLocation(program, "uMVPMatrix")
        normalMatrixLocation = GLES20.glGetUniformLocation(program, "uNormalMatrix")
        lightMixLocation = GLES20.glGetUniformLocation(program, "uLightMix")
        gridOnLocation = GLES20.glGetUniformLocation(program, "uGridOn")
        gridSizeLocation = GLES20.glGetUniformLocation(program, "uGridSize")
        GLES20.glEnableVertexAttribArray(positionLocation)
        GLES20.glEnableVertexAttribArray(texCoordLocation)
        // 面片不携带法线：禁用法线属性并给固定常量，片元光照恒为 1（与旧无光照观感一致）
        GLES20.glDisableVertexAttribArray(normalLocation)
        GLES20.glVertexAttrib3f(normalLocation, 0f, 0f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        texture[0]?.let { skinTextureId = uploadTexture(skinTextureId, it) }
        texture[1]?.let { capeTextureId = uploadTexture(capeTextureId, it) }
    }

    fun onSurfaceChanged(width: Int, height: Int) {
        viewportW = width
        viewportH = height
        // surface 尺寸为 0 时开不出有效 viewport，宽高比还会污染投影矩阵，跳过等下一个有效尺寸
        if (width <= 0 || height <= 0) {
            return
        }
        GLES20.glViewport(0, 0, width, height)
        Matrix.perspectiveM(projMatrix, 0, FOV, width.toFloat() / height, NEAR_PLANE, FAR_PLANE)
    }

    fun onDrawFrame(deltaSeconds: Float) {
        consumePendingUpdate()
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        elapsed += deltaSeconds
        if (recentering) {
            // 偏航归一化到 ±180 后与俯仰一起指数收敛回正面
            rotationY = wrapDegrees(rotationY)
            val nextYaw = rotationY * exp(-deltaSeconds / RECENTER_TAU)
            rotationY = if (abs(nextYaw) < RECENTER_EPSILON) 0f else nextYaw
            val nextPitch = rotationX * exp(-deltaSeconds / RECENTER_TAU)
            rotationX = if (abs(nextPitch) < RECENTER_EPSILON) 0f else nextPitch
            if (rotationY == 0f && rotationX == 0f) {
                recentering = false
            }
        }
        animation.update(model, deltaSeconds)

        val distance = cameraDistance()
        // 取景中心随动画垂直偏移（如「坐下」整体下沉 12 像素）：眼位与注视点一起下移，构图大小不变、不裁脚
        val targetY = animation.cameraTargetY
        Matrix.setLookAtM(viewMatrix, 0, 0f, targetY, distance, 0f, targetY, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(pvMatrix, 0, projMatrix, 0, viewMatrix, 0)
        // 玩家整体偏移与旋转（动画驱动，XYZ 序同部件）→ 模型整体旋转（拖动手势）：先 X 后 Y，与旧版固定管线旋转顺序一致
        Matrix.setIdentityM(wrapperMatrix, 0)
        Matrix.translateM(wrapperMatrix, 0, model.rootX, model.rootY, model.rootZ)
        Matrix.rotateM(
            wrapperMatrix,
            0,
            Math.toDegrees(model.rootRotationX.toDouble()).toFloat(),
            1f,
            0f,
            0f
        )
        Matrix.rotateM(
            wrapperMatrix,
            0,
            Math.toDegrees(model.rootRotationY.toDouble()).toFloat(),
            0f,
            1f,
            0f
        )
        Matrix.rotateM(
            wrapperMatrix,
            0,
            Math.toDegrees(model.rootRotationZ.toDouble()).toFloat(),
            0f,
            0f,
            1f
        )
        val squash = currentSquash()
        if (squash < 1f) {
            // 点按压扁以脚底为支点：Y 压缩、XZ 等比鼓出
            val bulge = 1f + (1f - squash) * 0.5f
            Matrix.translateM(wrapperMatrix, 0, 0f, SQUASH_PIVOT_Y, 0f)
            Matrix.scaleM(wrapperMatrix, 0, bulge, squash, bulge)
            Matrix.translateM(wrapperMatrix, 0, 0f, -SQUASH_PIVOT_Y, 0f)
        }
        if (model.rootScaleY != 1f || model.rootScaleXZ != 1f) {
            // 动画驱动的整体形变（Q 弹压扁拉伸），同样以脚底为支点
            Matrix.translateM(wrapperMatrix, 0, 0f, SQUASH_PIVOT_Y, 0f)
            Matrix.scaleM(wrapperMatrix, 0, model.rootScaleXZ, model.rootScaleY, model.rootScaleXZ)
            Matrix.translateM(wrapperMatrix, 0, 0f, -SQUASH_PIVOT_Y, 0f)
        }
        Matrix.rotateM(wrapperMatrix, 0, rotationX, 1f, 0f, 0f)
        Matrix.rotateM(wrapperMatrix, 0, rotationY, 0f, 1f, 0f)

        GLES20.glUseProgram(program)
        GLES20.glUniform1f(gridOnLocation, if (gridEnabled) 1f else 0f)
        GLES20.glUniform2f(gridSizeLocation, gridW, gridH)
        snapEntries.clear()
        if (skinTextureId != 0) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, skinTextureId)
            for (part in model.skinParts) {
                drawPart(part, 0)
            }
        }
        if (capeTextureId != 0) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, capeTextureId)
            drawPart(model.cape, 1)
        }
        val inv = FloatArray(16)
        if (Matrix.invertM(inv, 0, pvMatrix, 0)) {
            pickSnapshot = PickSnapshot(inv, ArrayList(snapEntries))
        }
        val req = pendingPick
        if (req != null) {
            pendingPick = null
            runPick(req)
        }
    }

    // ---- 3D 绘画：FBO 拾取实现 ----

    private fun runPick(req: PickRequest) {
        if (pickProgram == 0 || viewportW <= 1 || viewportH <= 1) {
            pickMainHandler.post { req.cb(-1, 0, 0) }
            return
        }
        if (pickFbo == 0 || pickFboW != viewportW || pickFboH != viewportH) {
            deletePickFbo()
            val fb = IntArray(1); GLES20.glGenFramebuffers(1, fb, 0); pickFbo = fb[0]
            val tx = IntArray(1); GLES20.glGenTextures(1, tx, 0); pickFboTex = tx[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, pickFboTex)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, viewportW, viewportH, 0,
                GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
            val rb = IntArray(1); GLES20.glGenRenderbuffers(1, rb, 0); pickFboDepth = rb[0]
            GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, pickFboDepth)
            GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16, viewportW, viewportH)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, pickFbo)
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, pickFboTex, 0)
            GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_RENDERBUFFER, pickFboDepth)
            pickFboW = viewportW
            pickFboH = viewportH
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, pickFbo)
        GLES20.glViewport(0, 0, pickFboW, pickFboH)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glDepthMask(true)
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(pickProgram)
        GLES20.glEnableVertexAttribArray(pickPosLoc)
        GLES20.glEnableVertexAttribArray(pickTexLoc)
        if (skinTextureId != 0) { for (part in model.skinParts) drawPartPick(part, 0) }
        if (capeTextureId != 0) drawPartPick(model.cape, 1)
        val w = pickFboW; val h = pickFboH
        val px = (((req.nx + 1f) * 0.5f) * w).toInt().coerceIn(0, w - 1)
        val py = (((req.ny + 1f) * 0.5f) * h).toInt().coerceIn(0, h - 1)
        // GLES20.glReadPixels 的 Buffer 参数必须是 native-order 直接缓冲区：
        // 旧实现用 ByteBuffer.wrap(ByteArray) 堆缓冲区，JNI 每帧抛 IllegalArgumentException 被渲染循环吞掉，
        // 回调恒为 -1 → 3D 绘画在模型上怎么也涂不上色（模拟器实测暴露）。
        val bb = java.nio.ByteBuffer.allocateDirect(4).order(java.nio.ByteOrder.nativeOrder())
        bb.position(0)
        GLES20.glReadPixels(px, py, 1, 1, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, bb)
        bb.position(0)
        val buf = ByteArray(4)
        bb.get(buf)
        // 恢复主画面状态
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, viewportW, viewportH)
        GLES20.glUseProgram(program)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDisableVertexAttribArray(pickPosLoc)
        GLES20.glDisableVertexAttribArray(pickTexLoc)
        GLES20.glEnableVertexAttribArray(positionLocation)
        GLES20.glEnableVertexAttribArray(texCoordLocation)
        GLES20.glDisableVertexAttribArray(normalLocation)
        GLES20.glVertexAttrib3f(normalLocation, 0f, 0f, 1f)
        val a = buf[3].toInt() and 0xFF
        if (a == 0) {
            // 离屏帧缓冲没读到命中（个别 GPU 驱动 FBO 深度附件不可用）：退回同帧快照的 CPU 射线拾取
            val hit = pick(req.nx, req.ny)
            pickMainHandler.post {
                if (hit != null) req.cb(hit.target, hit.x, hit.y) else req.cb(-1, 0, 0)
            }
            return
        }
        val target = (buf[2].toInt() and 0xFF).let { if (it > 127) 1 else 0 }
        val texW = if (target == 1) (texture[1]?.width ?: 64) else (texture[0]?.width ?: 64)
        val texH = if (target == 1) (texture[1]?.height ?: 32) else (texture[0]?.height ?: 64)
        val u = (buf[0].toInt() and 0xFF) / 255f
        val v = (buf[1].toInt() and 0xFF) / 255f
        val tx = (u * texW).toInt().coerceIn(0, texW - 1)
        val ty = (v * texH).toInt().coerceIn(0, texH - 1)
        pickMainHandler.post { req.cb(target, tx, ty) }
    }

    private fun deletePickFbo() {
        if (pickFbo != 0) { GLES20.glDeleteFramebuffers(1, intArrayOf(pickFbo), 0); pickFbo = 0 }
        if (pickFboTex != 0) { GLES20.glDeleteTextures(1, intArrayOf(pickFboTex), 0); pickFboTex = 0 }
        if (pickFboDepth != 0) { GLES20.glDeleteRenderbuffers(1, intArrayOf(pickFboDepth), 0); pickFboDepth = 0 }
    }

    /** 拾取绘制：只画第一层面片（第二层体素不参与），颜色写入 (u, v, target, 1) */
    private fun drawPartPick(part: PlayerModel.Part, target: Int) {
        val mesh = part.meshes.firstOrNull() ?: return
        System.arraycopy(wrapperMatrix, 0, modelMatrix, 0, 16)
        Matrix.translateM(modelMatrix, 0, part.posX, part.posY, part.posZ)
        Matrix.rotateM(modelMatrix, 0, Math.toDegrees(part.rotationX.toDouble()).toFloat(), 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, Math.toDegrees(part.rotationY.toDouble()).toFloat(), 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, Math.toDegrees(part.rotationZ.toDouble()).toFloat(), 0f, 0f, 1f)
        Matrix.translateM(modelMatrix, 0, part.pivotX, part.pivotY, part.pivotZ)
        Matrix.translateM(modelMatrix, 0, mesh.offsetX, mesh.offsetY, mesh.offsetZ)
        Matrix.multiplyMM(mvpMatrix, 0, pvMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(pickMvpLoc, 1, false, mvpMatrix, 0)
        GLES20.glUniform1f(pickTargetLoc, target.toFloat())
        mesh.box.draw(pickPosLoc, pickTexLoc)
    }

    private fun buildPickProgram(): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, PICK_VERTEX_SHADER)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, PICK_FRAGMENT_SHADER)
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, vs)
        GLES20.glAttachShader(p, fs)
        GLES20.glLinkProgram(p)
        val st = IntArray(1)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, st, 0)
        if (st[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(p)
            GLES20.glDeleteProgram(p)
            throw IllegalStateException("Pick shader link failed: $log")
        }
        return p
    }

    /**
     * 3D 绘画用：直接替换纹理位图（已是目标尺寸 64×64 皮肤 / 64×32 披风），跳过格式归一化。
     * 须在 UI 线程调用；[slim] 为当前手臂模型。
     */
    fun paintUpdate(skin: Bitmap?, cape: Bitmap?, slim: Boolean) {
        texture = arrayOf(skin, cape)
        pendingSkin = skin
        pendingCape = cape
        pendingSlim = slim
        pendingHasUpdate = true
    }

    /**
     * 屏幕归一化坐标（[-1,1]，x 向右、y 向上）射线拾取：返回最近命中面的贴图像素。
     * UI 线程调用，读取最近一帧快照；未命中返回 null。
     */
    fun pick(nx: Float, ny: Float): PickHit? {
        val snap = pickSnapshot ?: return null
        val near = unproject(snap.invPv, nx, ny, -1f)
        val far = unproject(snap.invPv, nx, ny, 1f)
        var ox = near[0]; var oy = near[1]; var oz = near[2]
        var dx = far[0] - near[0]; var dy = far[1] - near[1]; var dz = far[2] - near[2]
        var bestT = Float.MAX_VALUE
        var best: PickHit? = null
        val inv = FloatArray(16)
        for (e in snap.entries) {
            if (!Matrix.invertM(inv, 0, e.matrix, 0)) continue
            // 射线起点/方向转入网格局部空间
            val lo = transformPoint(inv, ox, oy, oz)
            val ld = transformDir(inv, dx, dy, dz)
            val b = e.box
            val hit = rayBox(lo, ld, b.hx, b.hy, b.hz) ?: continue
            if (hit[0] < bestT) {
                bestT = hit[0]
                val face = hit[1].toInt()
                val px = localToTexel(b, face, hit[2], hit[3], hit[4])
                if (px != null) best = PickHit(e.target, px[0], px[1])
            }
        }
        return best
    }

    private fun unproject(invPv: FloatArray, nx: Float, ny: Float, nz: Float): FloatArray {
        val v = floatArrayOf(nx, ny, nz, 1f)
        val out = FloatArray(4)
        Matrix.multiplyMV(out, 0, invPv, 0, v, 0)
        val w = if (out[3] != 0f) 1f / out[3] else 1f
        return floatArrayOf(out[0] * w, out[1] * w, out[2] * w)
    }

    private fun transformPoint(m: FloatArray, x: Float, y: Float, z: Float): FloatArray {
        val out = FloatArray(4)
        Matrix.multiplyMV(out, 0, m, 0, floatArrayOf(x, y, z, 1f), 0)
        return floatArrayOf(out[0], out[1], out[2])
    }

    private fun transformDir(m: FloatArray, x: Float, y: Float, z: Float): FloatArray {
        val out = FloatArray(4)
        Matrix.multiplyMV(out, 0, m, 0, floatArrayOf(x, y, z, 0f), 0)
        return floatArrayOf(out[0], out[1], out[2])
    }

    /** 射线与轴对齐盒求交：返回 [t, face, lx, ly, lz]，未命中 null */
    private fun rayBox(o: FloatArray, d: FloatArray, hx: Float, hy: Float, hz: Float): FloatArray? {
        var tmin = -Float.MAX_VALUE
        var tmax = Float.MAX_VALUE
        var axis = -1
        var sign = 0
        val mins = floatArrayOf(-hx, -hy, -hz)
        val maxs = floatArrayOf(hx, hy, hz)
        for (i in 0 until 3) {
            if (abs(d[i]) < 1e-8f) {
                if (o[i] < mins[i] || o[i] > maxs[i]) return null
            } else {
                var t1 = (mins[i] - o[i]) / d[i]
                var t2 = (maxs[i] - o[i]) / d[i]
                var s = -1
                if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp; s = 1 }
                if (t1 > tmin) { tmin = t1; axis = i; sign = s }
                if (t2 < tmax) tmax = t2
                if (tmin > tmax) return null
            }
        }
        if (tmax < 0f || axis < 0) return null
        val t = if (tmin >= 0f) tmin else tmax
        val x = o[0] + d[0] * t
        val y = o[1] + d[1] * t
        val z = o[2] + d[2] * t
        // 面序号同 BoxMesh：前(+Z)=0 后(-Z)=1 右(-X)=2 左(+X)=3 上(+Y)=4 下(-Y)=5
        val face = when (axis) {
            2 -> if (sign < 0) 1 else 0
            0 -> if (sign < 0) 2 else 3
            else -> if (sign < 0) 5 else 4
        }
        return floatArrayOf(t, face.toFloat(), x, y, z)
    }

    /** 局部命中点按该面 UV 矩形映射到贴图像素；落在矩形外（透明留白区）返回 null */
    private fun localToTexel(b: BoxMesh, face: Int, x: Float, y: Float, z: Float): IntArray? {
        val hx = b.hx; val hy = b.hy; val hz = b.hz
        if (hx <= 0f || hy <= 0f || hz <= 0f) return null
        var fu = 0f
        var fv = 0f
        when (face) {
            0 -> { fu = (x + hx) / (2 * hx); fv = (hy - y) / (2 * hy) }
            1 -> { fu = (hx - x) / (2 * hx); fv = (hy - y) / (2 * hy) }
            2 -> { fu = (z + hz) / (2 * hz); fv = (hy - y) / (2 * hy) }
            3 -> { fu = (hz - z) / (2 * hz); fv = (hy - y) / (2 * hy) }
            4 -> { fu = (x + hx) / (2 * hx); fv = (z + hz) / (2 * hz) }
            5 -> { fu = (x + hx) / (2 * hx); fv = (z + hz) / (2 * hz) }
        }
        fu = fu.coerceIn(0f, 0.9999f)
        fv = fv.coerceIn(0f, 0.9999f)
        val r = b.faceUvs[face]
        val u = r[0] + (r[2] - r[0]) * fu
        val v = r[1] + (r[3] - r[1]) * fv
        val ix = floor(u).toInt()
        val iy = floor(v).toInt()
        return intArrayOf(ix.coerceAtLeast(0), iy.coerceAtLeast(0))
    }

    // ---- 内部实现 ----

    /** 当前压扁系数（1 为原状）：阻尼弹簧脉冲，t=0 瞬间压至最低点后振荡回弹 */
    private fun currentSquash(): Float {
        if (squashStart < 0f) {
            return 1f
        }
        val t = elapsed - squashStart
        if (t > SQUASH_DURATION) {
            squashStart = -1f
            return 1f
        }
        return 1f - SQUASH_DEPTH * exp(-SQUASH_DAMPING * t) * cos(SQUASH_FREQUENCY * t)
    }

    /** 归一化角度到 (-180, 180] */
    private fun wrapDegrees(degrees: Float): Float {
        val wrapped = (degrees + 180f) % 360f
        return (if (wrapped < 0f) wrapped + 360f else wrapped) - 180f
    }

    private fun drawPart(part: PlayerModel.Part, target: Int) {
        for ((index, mesh) in part.meshes.withIndex()) {
            // 第二层（index 1）在 overlayEnabled=false 时必须整层跳过：旧实现只替换了体素化分支，
            // 面片 else 分支仍照画第二层盒子，空白模板整张不透明时会盖住第一层，
            // 导致 3D 绘画涂在底层的颜色被第二层挡住（模拟器实测「涂不上色」根因之二）。
            if (index == 1 && !overlayEnabled) continue
            // wrapper 旋转 → 部件挂点 → 部件旋转（XYZ 顺序，同 three.js）→ pivot → 网格偏移
            System.arraycopy(wrapperMatrix, 0, modelMatrix, 0, 16)
            Matrix.translateM(modelMatrix, 0, part.posX, part.posY, part.posZ)
            Matrix.rotateM(
                modelMatrix,
                0,
                Math.toDegrees(part.rotationX.toDouble()).toFloat(),
                1f,
                0f,
                0f
            )
            Matrix.rotateM(
                modelMatrix,
                0,
                Math.toDegrees(part.rotationY.toDouble()).toFloat(),
                0f,
                1f,
                0f
            )
            Matrix.rotateM(
                modelMatrix,
                0,
                Math.toDegrees(part.rotationZ.toDouble()).toFloat(),
                0f,
                0f,
                1f
            )
            Matrix.translateM(modelMatrix, 0, part.pivotX, part.pivotY, part.pivotZ)
            Matrix.translateM(modelMatrix, 0, mesh.offsetX, mesh.offsetY, mesh.offsetZ)

            if (target == 1 || index == 0 || overlayEnabled) {
                snapEntries.add(PickEntry(modelMatrix.clone(), mesh.box, target))
            }
            val solid = if (index == 1 && overlayEnabled) part.solidLayer else null
            if (solid != null) {
                // 体素立方体先画（写深度，方向光照）。体素空间 x/z 与部件局部空间反向
                // （同 GLTF 资产经 blockbench_export 节点 rotY(180°) 对齐），绘制矩阵补同款旋转
                System.arraycopy(modelMatrix, 0, solidMatrix, 0, 16)
                Matrix.rotateM(solidMatrix, 0, 180f, 0f, 1f, 0f)
                Matrix.multiplyMM(solidMvpMatrix, 0, pvMatrix, 0, solidMatrix, 0)
                GLES20.glUniformMatrix4fv(mvpMatrixLocation, 1, false, solidMvpMatrix, 0)
                GLES20.glUniformMatrix4fv(normalMatrixLocation, 1, false, solidMatrix, 0)
                solid.layer.draw(
                    positionLocation,
                    texCoordLocation,
                    normalLocation,
                    lightMixLocation,
                    mvpMatrixLocation,
                    normalMatrixLocation,
                    solidMvpMatrix,
                    solidMatrix
                )
                // 第二遍：全不透明像素已由体素呈现，面片仅用于呈现半透明像素——
                // 关深度写（不遮挡披风等后续混合）并把深度比较收紧为 GL_LESS
                // （面片位于体素表面内侧，深度量化同值时不盖染立方体）
                GLES20.glDepthMask(false)
                GLES20.glDepthFunc(GLES20.GL_LESS)
                bindUnlitAttribs()
                Matrix.multiplyMM(mvpMatrix, 0, pvMatrix, 0, modelMatrix, 0)
                GLES20.glUniformMatrix4fv(mvpMatrixLocation, 1, false, mvpMatrix, 0)
                mesh.box.draw(positionLocation, texCoordLocation)
                GLES20.glDepthFunc(GLES20.GL_LEQUAL)
                GLES20.glDepthMask(true)
            } else {
                bindUnlitAttribs()
                Matrix.multiplyMM(mvpMatrix, 0, pvMatrix, 0, modelMatrix, 0)
                GLES20.glUniformMatrix4fv(mvpMatrixLocation, 1, false, mvpMatrix, 0)
                mesh.box.draw(positionLocation, texCoordLocation)
            }
        }
    }

    /** 面片绘制前的属性/uniform 状态：法线属性禁用（固定常量），光照混合为 0（无光照） */
    private fun bindUnlitAttribs() {
        GLES20.glDisableVertexAttribArray(normalLocation)
        GLES20.glVertexAttrib3f(normalLocation, 0f, 0f, 1f)
        GLES20.glUniform1f(lightMixLocation, 0f)
    }

    private fun cameraDistance(): Float {
        // 动画内容（如举起双手蹦跳的抬升）会越过取景上沿时，由动画声明固定后拉量，
        // 整个动画期间保持同一取景，不随动画内部相位变化
        val distance = 4.5f + 16.5f / FOV_TAN / ZOOM / scale + animation.cameraPullback
        return distance.coerceIn(10f, 256f)
    }

    /** 在 UI 线程做皮肤归一化（旧格式转换/slim 检测），归一化结果回写 [texture] 供 surface 重建时重上传，再交由渲染线程下一帧消费 */
    private fun scheduleTextureUpdate(skin: Bitmap?, cape: Bitmap?, slimOverride: Boolean?) {
        Schedulers.androidUIThread().execute {
            try {
                // GV1.0.2 修复：无皮肤位图（新装/未设皮肤/文件缺失）时回退默认 Alex 皮肤。
                // 原实现把 null 直接交给 NormalizedSkin 构造，texture.getWidth() 空指针直接崩主线程。
                val useDefault = skin == null
                val src = skin ?: com.tungsten.fcl.game.TexturesLoader
                    .getDefaultSkin(com.tungsten.fclcore.auth.yggdrasil.TextureModel.ALEX).image()
                val normalized = NormalizedSkin(src)
                val normalizedSkin =
                    if (normalized.isOldFormat) normalized.normalizedTexture else normalized.originalTexture
                // surface 重建重上传时会按 64x64 布局的 UV 采样，texture 若存原始 64x32 位图会导致渲染错乱
                texture = arrayOf(normalizedSkin, cape)
                pendingSkin = normalizedSkin
                pendingCape = cape
                pendingSlim = slimOverride ?: if (useDefault) true else normalized.isSlim
                pendingHasUpdate = true
            } catch (e: Exception) {
                // InvalidSkinException 之外（如坏图/解码失败）也不允许把异常抛回主线程
                e.printStackTrace()
                Toast.makeText(appContext, "Skin Renderer: $e", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun consumePendingUpdate() {
        if (!pendingHasUpdate) {
            return
        }
        pendingHasUpdate = false
        model.setSlim(pendingSlim)
        pendingSkin?.let {
            skinTextureId = uploadTexture(skinTextureId, it)
            // 用皮肤像素重建体素化第二层（3D 皮肤层开启时的实心渲染网格）
            if (overlayEnabled) {
                val pixels = IntArray(it.width * it.height)
                it.getPixels(pixels, 0, it.width, 0, 0, it.width, it.height)
                model.rebuildSolidLayers(pixels, it.width)
            }
        }
        pendingSkin = null
        val cape = pendingCape
        if (cape != null) {
            capeTextureId = uploadTexture(capeTextureId, cape)
        } else if (capeTextureId != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(capeTextureId), 0)
            capeTextureId = 0
        }
        pendingCape = null
    }

    private fun uploadTexture(existing: Int, bitmap: Bitmap): Int {
        if (existing != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(existing), 0)
        }
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLES20.glTexParameteri(
            GLES20.GL_TEXTURE_2D,
            GLES20.GL_TEXTURE_MIN_FILTER,
            GLES20.GL_NEAREST
        )
        GLES20.glTexParameteri(
            GLES20.GL_TEXTURE_2D,
            GLES20.GL_TEXTURE_MAG_FILTER,
            GLES20.GL_NEAREST
        )
        GLES20.glTexParameteri(
            GLES20.GL_TEXTURE_2D,
            GLES20.GL_TEXTURE_WRAP_S,
            GLES20.GL_CLAMP_TO_EDGE
        )
        GLES20.glTexParameteri(
            GLES20.GL_TEXTURE_2D,
            GLES20.GL_TEXTURE_WRAP_T,
            GLES20.GL_CLAMP_TO_EDGE
        )
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        return ids[0]
    }

    private fun buildProgram(): Int {
        val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vertexShader)
        GLES20.glAttachShader(program, fragmentShader)
        GLES20.glLinkProgram(program)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(program)
            GLES20.glDeleteProgram(program)
            throw IllegalStateException("Skin shader link failed: $log")
        }
        return program
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw IllegalStateException("Skin shader compile failed: $log")
        }
        return shader
    }

    companion object {
        private const val VERTEX_SHADER = """
            uniform mat4 uMVPMatrix;
            uniform mat4 uNormalMatrix;
            attribute vec4 aPosition;
            attribute vec2 aTexCoord;
            attribute vec3 aNormal;
            varying vec2 vTexCoord;
            varying vec3 vNormal;
            void main() {
                gl_Position = uMVPMatrix * aPosition;
                vTexCoord = aTexCoord;
                vNormal = (uNormalMatrix * vec4(aNormal, 0.0)).xyz;
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexture;
            uniform float uLightMix;
            uniform float uGridOn;
            uniform vec2 uGridSize;
            varying vec2 vTexCoord;
            varying vec3 vNormal;
            void main() {
                vec4 color = texture2D(uTexture, vTexCoord);
                if (color.a < 0.1) discard;
                // 体素第二层：环境光 0.70 + 方向漫反射 0.42（光源归一化 (2,4,3)，同 Axolotl）；
                // 面片 uLightMix=0 保持无光照观感
                float light = mix(1.0, 0.70 + 0.42 * max(dot(normalize(vNormal), vec3(0.371, 0.743, 0.557)), 0.0), uLightMix);
                vec3 rgb = color.rgb * light;
                // 3D 绘画像素网格：贴图坐标换算成像素格，靠格边界处压暗成线（每 1 个贴图像素一格）
                if (uGridOn > 0.5) {
                    vec2 t = vTexCoord * uGridSize;
                    vec2 f = fract(t);
                    vec2 d = min(f, 1.0 - f);
                    float g = 1.0 - smoothstep(0.025, 0.075, min(d.x, d.y));
                    rgb = mix(rgb, rgb * 0.30, g * 0.9);
                }
                gl_FragColor = vec4(rgb, color.a);
            }
        """

        private const val PICK_VERTEX_SHADER = """
            uniform mat4 uMVPMatrix;
            attribute vec4 aPosition;
            attribute vec2 aTexCoord;
            varying vec2 vTexCoord;
            void main() {
                gl_Position = uMVPMatrix * aPosition;
                vTexCoord = aTexCoord;
            }
        """

        private const val PICK_FRAGMENT_SHADER = """
            precision mediump float;
            uniform float uTarget;
            varying vec2 vTexCoord;
            void main() {
                gl_FragColor = vec4(vTexCoord.x, vTexCoord.y, uTarget, 1.0);
            }
        """

        private const val FOV = 50f
        private const val ZOOM = 0.9f
        private const val NEAR_PLANE = 0.5f
        private const val FAR_PLANE = 1500f
        private const val MIN_SCALE = 0.7f
        private const val MAX_SCALE = 2.0f
        private const val ROTATE_STEP = 2f

        /** 拖拽松手后偏航回正的时间常数（秒） */
        private const val RECENTER_TAU = 0.35f

        /** 偏航回正的收敛阈值（度），小于此直接归零结束 */
        private const val RECENTER_EPSILON = 0.1f

        /** 点按压扁深度（相对模型高度）与弹簧参数 */
        private const val SQUASH_DEPTH = 0.08f
        private const val SQUASH_DAMPING = 10f
        private const val SQUASH_FREQUENCY = 24f

        /** 点按压扁弹簧截断时长（秒） */
        private const val SQUASH_DURATION = 1f

        /** 压扁/形变支点：模型脚底的局部 y */
        private const val SQUASH_PIVOT_Y = -16f

        private val FOV_TAN = tan(Math.toRadians(FOV / 2.0)).toFloat()

        private fun defaultSkin(): Bitmap =
            BitmapFactory.decodeStream(SkinRenderer::class.java.getResourceAsStream("/assets/img/alex.png"))
    }
}
