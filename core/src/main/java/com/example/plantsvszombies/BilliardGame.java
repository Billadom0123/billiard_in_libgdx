package com.example.plantsvszombies;

import com.badlogic.gdx.Game;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.physics.box2d.*;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.badlogic.gdx.utils.viewport.Viewport;

/** {@link com.badlogic.gdx.ApplicationListener} implementation shared by all platforms. */
public class BilliardGame extends Game {
    // 像素-米换算（Box2D使用米制）
    public static final float PPM = 100f; // 100 像素 = 1 米

    // 渲染
    private ShapeRenderer shapeRenderer;
    private OrthographicCamera camera;
    private Viewport viewport; // FitViewport 保持等比

    // 物理
    private World world;
    private float accumulator = 0f;
    private static final float TIME_STEP = 1f / 120f;
    private static final int VEL_ITERS = 8;
    private static final int POS_ITERS = 3;

    private Array<Ball> balls;

    // 虚拟世界尺寸（像素为单位）
    private static final float VIRTUAL_WIDTH = 1280f;
    private static final float VIRTUAL_HEIGHT = 720f;

    // 球桌（像素坐标系）
    private float tableLeft;
    private float tableRight;
    private float tableTop;
    private float tableBottom;

    // 桌边留白（库边厚度，像素）
    private static final float CUSHION = 40f;

    // 击球（球杆）相关
    private Ball cueBall;                 // 白球
    private Cue cue;                      // 球杆
    private static final float SLEEP_SPEED = 0.05f; // 静止阈值（像素/秒）

    @Override
    public void create() {
        shapeRenderer = new ShapeRenderer();

        // 相机 + 视口
        camera = new OrthographicCamera();
        viewport = new FitViewport(VIRTUAL_WIDTH, VIRTUAL_HEIGHT, camera);
        viewport.apply(true);
        camera.position.set(VIRTUAL_WIDTH * 0.5f, VIRTUAL_HEIGHT * 0.5f, 0f);
        camera.update();

        // 物理世界（无重力）
        Box2D.init();
        world = new World(new Vector2(0f, 0f), true);

        balls = new Array<>();

        // 球桌边界（像素）
        updateTableBounds((int) VIRTUAL_WIDTH, (int) VIRTUAL_HEIGHT);
        createTableWalls();

        // 初始化球（像素坐标/半径），内部转换为米
        float cx = (tableLeft + tableRight) * 0.5f;
        float cy = (tableBottom + tableTop) * 0.5f;

        cueBall = new Ball(world, cx - 120, cy + 0, 16, Color.WHITE,
                1f, 0.02f, 0.98f, 1.2f, 0.5f, true);
        balls.add(cueBall);

        Ball b1 = new Ball(world, cx + 60, cy + 20, 16, Color.RED,
                1f, 0.02f, 0.98f, 1.2f, 0.5f, true);
        Ball b2 = new Ball(world, cx + 100, cy - 40, 16, Color.BLUE,
                1f, 0.02f, 0.98f, 1.2f, 0.5f, true);
        Ball b3 = new Ball(world, cx + 140, cy + 0, 16, Color.YELLOW,
                1f, 0.02f, 0.98f, 1.2f, 0.5f, true);
        balls.add(b1);
        balls.add(b2);
        balls.add(b3);

        // 初速度（将像素/秒转换为米/秒）
        cueBall.body.setLinearVelocity(new Vector2(180f / PPM, 60f / PPM));
        b1.body.setLinearVelocity(new Vector2(-120f / PPM, 80f / PPM));
        b2.body.setLinearVelocity(new Vector2(-60f / PPM, -100f / PPM));
        b3.body.setLinearVelocity(new Vector2(0f / PPM, 120f / PPM));

        // 创建球杆（可换不同参数代表不同球杆）
        cue = new Cue(
                cueBall,
                700f,                // 最大力度（像素/秒）
                140f,                // 瞄准线长度（像素）
                6f,                  // 球杆厚度（像素）
                new Color(0.55f, 0.37f, 0.2f, 1f), // 球杆颜色（棕色）
                new Color(1f, 1f, 1f, 0.9f),       // 瞄准线颜色
                new Color(1f, 1f, 1f, 0.6f)        // 十字颜色
        );

        // 输入：鼠标移动瞄准，左键点击击球
        Gdx.input.setInputProcessor(new InputAdapter() {
            @Override
            public boolean mouseMoved(int screenX, int screenY) {
                Vector2 p = screenToWorld(screenX, screenY);
                // 未拖拽时更新瞄准点，便于预瞄准
                if (cue != null && !cue.isDragging()) cue.setAim(p.x, p.y);
                return false;
            }

            @Override
            public boolean touchDragged(int screenX, int screenY, int pointer) {
                Vector2 p = screenToWorld(screenX, screenY);
                if (cue != null && cue.isDragging()) {
                    cue.dragTo(p.x, p.y);
                    return true;
                }
                // 未进入拖拽时也允许调整瞄准
                if (cue != null) cue.setAim(p.x, p.y);
                return false;
            }

            @Override
            public boolean touchDown(int screenX, int screenY, int pointer, int button) {
                if (button == Input.Buttons.LEFT) {
                    if (!allBallsSleeping() || cue == null) return false;
                    Vector2 p = screenToWorld(screenX, screenY);
                    cue.setAim(p.x, p.y);
                    cue.startDrag();
                    return true;
                }
                return false;
            }

            @Override
            public boolean touchUp(int screenX, int screenY, int pointer, int button) {
                if (button == Input.Buttons.LEFT) {
                    if (cue != null && cue.isDragging()) {
                        // 释放并出杆（力度按拖拽距离比例）
                        cue.releaseAndShoot();
                        return true;
                    }
                }
                return false;
            }
        });
    }

    private void createTableWalls() {
        // 四条边界线（像素->米）
        BodyDef bd = new BodyDef();
        bd.type = BodyDef.BodyType.StaticBody;
        Body wallBody = world.createBody(bd);

        FixtureDef fd = new FixtureDef();
        fd.restitution = 0.98f;
        fd.friction = 0.02f;

        // 下边
        EdgeShape e = new EdgeShape();
        e.set(tableLeft / PPM, tableBottom / PPM, tableRight / PPM, tableBottom / PPM);
        fd.shape = e; wallBody.createFixture(fd); e.dispose();
        // 上边
        e = new EdgeShape();
        e.set(tableLeft / PPM, tableTop / PPM, tableRight / PPM, tableTop / PPM);
        fd.shape = e; wallBody.createFixture(fd); e.dispose();
        // 左边
        e = new EdgeShape();
        e.set(tableLeft / PPM, tableBottom / PPM, tableLeft / PPM, tableTop / PPM);
        fd.shape = e; wallBody.createFixture(fd); e.dispose();
        // 右边
        e = new EdgeShape();
        e.set(tableRight / PPM, tableBottom / PPM, tableRight / PPM, tableTop / PPM);
        fd.shape = e; wallBody.createFixture(fd); e.dispose();
    }

    private Vector2 screenToWorld(int screenX, int screenY) {
        Vector3 tmp = new Vector3(screenX, screenY, 0);
        viewport.unproject(tmp);
        return new Vector2(tmp.x, tmp.y);
    }

    private boolean allBallsSleeping() {
        for (int i = 0; i < balls.size; i++) {
            Vector2 v = balls.get(i).body.getLinearVelocity();
            float sp2 = (v.x * PPM) * (v.x * PPM) + (v.y * PPM) * (v.y * PPM);
            if (sp2 > SLEEP_SPEED * SLEEP_SPEED) return false;
        }
        return true;
    }

    private void updateTableBounds(int width, int height) {
        tableLeft = CUSHION;
        tableRight = width - CUSHION;
        tableBottom = CUSHION;
        tableTop = height - CUSHION;
    }

    @Override
    public void render() {
        ScreenUtils.clear(0.10f, 0.10f, 0.12f, 1f);

        float dt = Math.min(Gdx.graphics.getDeltaTime(), 1f / 30f);

        // 固定步长推进物理世界
        stepWorld(dt);

        // 绘制
        camera.update();
        shapeRenderer.setProjectionMatrix(camera.combined);

        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);
        drawTable();
        for (int i = 0; i < balls.size; i++) {
            balls.get(i).draw(shapeRenderer);
        }
        shapeRenderer.end();

        // 委托球杆绘制（仅在可击球时显示）
        cue.draw(shapeRenderer, allBallsSleeping());
    }

    private void stepWorld(float dt) {
        accumulator += dt;
        int steps = 0;
        while (accumulator >= TIME_STEP && steps < 6) {
            world.step(TIME_STEP, VEL_ITERS, POS_ITERS);
            accumulator -= TIME_STEP;
            steps++;
        }
        if (accumulator > 0.25f) accumulator = 0f;
    }

    private void drawTable() {
        float worldW = viewport.getWorldWidth();
        float worldH = viewport.getWorldHeight();

        // 桌布（绿色）
        shapeRenderer.setColor(0.09f, 0.34f, 0.17f, 1f);
        shapeRenderer.rect(tableLeft, tableBottom, tableRight - tableLeft, tableTop - tableBottom);

        // 库边（深色）
        shapeRenderer.setColor(0.07f, 0.07f, 0.07f, 1f);
        // 下库
        shapeRenderer.rect(0, 0, worldW, tableBottom);
        // 上库
        shapeRenderer.rect(0, tableTop, worldW, worldH - tableTop);
        // 左库
        shapeRenderer.rect(0, tableBottom, tableLeft, tableTop - tableBottom);
        // 右库
        shapeRenderer.rect(tableRight, tableBottom, worldW - tableRight, tableTop - tableBottom);
    }

    @Override
    public void resize(int width, int height) {
        viewport.update(width, height, true);
        updateTableBounds((int) viewport.getWorldWidth(), (int) viewport.getWorldHeight());
    }

    @Override
    public void dispose() {
        if (shapeRenderer != null) shapeRenderer.dispose();
        if (world != null) world.dispose();
    }
}
