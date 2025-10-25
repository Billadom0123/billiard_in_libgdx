package com.example.plantsvszombies;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector2;

/** 球杆：负责瞄准显示与对白球施加冲量（支持拖拽蓄力）。 */
public class Cue {
    private final Ball cueBall;

    // 外观/材质（现用颜色 + 长矩形代替）
    private final Color stickColor;
    private final Color aimLineColor;
    private final Color crossColor;

    // 参数（像素单位）
    private final float maxShotSpeedPxPerSec; // 最大力度（像素/秒）
    private final float aimLineLengthPx;      // 瞄准线最大显示长度（像素）
    private final float stickThicknessPx;     // 球杆可视厚度（像素）
    private final float stickBackLengthPx;    // 球杆从白球向后延伸长度（像素）
    private final float baseStickGapPx;       // 球杆与白球边缘的基础间隙（像素）
    private final float maxDragDistancePx;    // 最大蓄力拖拽距离（像素）
    private final float pullbackRangePx;      // 视觉后拉最大距离（像素）

    // 当前瞄准点（像素/世界渲染坐标）
    private final Vector2 aimWorld = new Vector2();

    // 拖拽状态
    private boolean dragging = false;

    public Cue(Ball cueBall,
               float maxShotSpeedPxPerSec,
               float aimLineLengthPx,
               float stickThicknessPx,
               Color stickColor,
               Color aimLineColor,
               Color crossColor) {
        this(cueBall, maxShotSpeedPxPerSec, aimLineLengthPx, stickThicknessPx,
                stickColor, aimLineColor, crossColor, Math.max(aimLineLengthPx, 180f));
    }

    public Cue(Ball cueBall,
               float maxShotSpeedPxPerSec,
               float aimLineLengthPx,
               float stickThicknessPx,
               Color stickColor,
               Color aimLineColor,
               Color crossColor,
               float maxDragDistancePx) {
        this.cueBall = cueBall;
        this.maxShotSpeedPxPerSec = maxShotSpeedPxPerSec;
        this.aimLineLengthPx = aimLineLengthPx;
        this.stickThicknessPx = stickThicknessPx;
        this.stickColor = new Color(stickColor);
        this.aimLineColor = new Color(aimLineColor);
        this.crossColor = new Color(crossColor);
        this.maxDragDistancePx = maxDragDistancePx;
        this.stickBackLengthPx = Math.max(aimLineLengthPx, 140f);
        this.baseStickGapPx = 6f;
        this.pullbackRangePx = maxDragDistancePx * 0.8f; // 视觉后拉上限（不等于实际拖拽上限）

        // 默认瞄准到白球右侧
        setAim(cueBall.body.getPosition().x * BilliardGame.PPM + 60f,
               cueBall.body.getPosition().y * BilliardGame.PPM);
    }

    public void setAim(float worldX, float worldY) {
        this.aimWorld.set(worldX, worldY);
    }

    public void startDrag() { this.dragging = true; }
    public void dragTo(float worldX, float worldY) { this.aimWorld.set(worldX, worldY); }
    public boolean isDragging() { return dragging; }

    /** 根据当前拖拽距离释放并击球（力度按距离比例上限为最大值）。 */
    public boolean releaseAndShoot() {
        if (!dragging) return false;
        dragging = false;
        return tryShootWithCharge(computeCharge());
    }

    /** 点击快速击球（最大力度）。 */
    public boolean tryShoot() {
        return tryShootWithCharge(1f);
    }

    private float computeCharge() {
        Vector2 posPx = cueBall.body.getPosition().cpy().scl(BilliardGame.PPM);
        float dx = aimWorld.x - posPx.x;
        float dy = aimWorld.y - posPx.y;
        float dist = (float) Math.sqrt(dx * dx + dy * dy);
        return Math.min(1f, dist / Math.max(1e-4f, maxDragDistancePx));
    }

    private boolean tryShootWithCharge(float charge01) {
        if (cueBall == null) return false;
        Vector2 posPx = cueBall.body.getPosition().cpy().scl(BilliardGame.PPM);
        float dx = aimWorld.x - posPx.x;
        float dy = aimWorld.y - posPx.y;
        float len2 = dx * dx + dy * dy;
        if (len2 < 1e-4f) return false;
        float len = (float) Math.sqrt(len2);
        float nx = dx / len;
        float ny = dy / len;

        float dv_mps = (maxShotSpeedPxPerSec * charge01) / BilliardGame.PPM; // 像素/秒 -> 米/秒
        float J = cueBall.body.getMass() * dv_mps;                            // 冲量大小
        cueBall.body.applyLinearImpulse(new Vector2(nx * J, ny * J), cueBall.body.getWorldCenter(), true);
        return true;
    }

    /** 绘制球杆与瞄准线；仅在允许击球时调用更合理。 */
    public void draw(ShapeRenderer renderer, boolean canShoot) {
        if (!canShoot || cueBall == null) return;

        Vector2 posPx = cueBall.body.getPosition().cpy().scl(BilliardGame.PPM);
        float dx = aimWorld.x - posPx.x;
        float dy = aimWorld.y - posPx.y;
        float len2 = dx * dx + dy * dy;
        if (len2 < 1e-4f) return;
        float len = (float) Math.sqrt(len2);
        float nx = dx / len;
        float ny = dy / len;

        // 固定显示长度的瞄准线（方向可视化，不作为力度依据）
        float lineLen = aimLineLengthPx;

        // 1) 瞄准线（白球向前）
        renderer.begin(ShapeRenderer.ShapeType.Line);
        renderer.setColor(aimLineColor);
        float x2 = posPx.x + nx * lineLen;
        float y2 = posPx.y + ny * lineLen;
        renderer.line(posPx.x, posPx.y, x2, y2);

        // 十字准星
        float cross = 6f;
        renderer.setColor(crossColor);
        renderer.line(aimWorld.x - cross, aimWorld.y, aimWorld.x + cross, aimWorld.y);
        renderer.line(aimWorld.x, aimWorld.y - cross, aimWorld.x, aimWorld.y + cross);
        renderer.end();

        // 2) 球杆矩形（白球向后）：以“球杆与球的距离”可视化力度
        float charge = computeCharge();
        float gapPx = baseStickGapPx + pullbackRangePx * charge; // 间隙随力度增长
        float startX = posPx.x - nx * (cueBall.radiusPixels + gapPx);
        float startY = posPx.y - ny * (cueBall.radiusPixels + gapPx);
        float endX = startX - nx * stickBackLengthPx;
        float endY = startY - ny * stickBackLengthPx;
        renderer.begin(ShapeRenderer.ShapeType.Filled);
        renderer.setColor(stickColor);
        renderer.rectLine(startX, startY, endX, endY, stickThicknessPx);
        renderer.end();
    }
}
