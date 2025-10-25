package com.example.plantsvszombies;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.physics.box2d.Body;
import com.badlogic.gdx.physics.box2d.BodyDef;
import com.badlogic.gdx.physics.box2d.CircleShape;
import com.badlogic.gdx.physics.box2d.FixtureDef;
import com.badlogic.gdx.physics.box2d.World;

public class Ball {
    public final Body body;
    public final float radiusPixels;
    public final float radiusMeters;
    public final Color color;

    public Ball(World world, float xPixels, float yPixels, float radiusPixels, Color color,
                float density, float friction, float restitution,
                float linearDamping, float angularDamping, boolean bullet) {
        this.radiusPixels = radiusPixels;
        this.radiusMeters = radiusPixels / BilliardGame.PPM;
        this.color = new Color(color);

        // 刚体
        BodyDef bd = new BodyDef();
        bd.type = BodyDef.BodyType.DynamicBody;
        bd.position.set(xPixels / BilliardGame.PPM, yPixels / BilliardGame.PPM);
        bd.linearDamping = linearDamping;   // 线性阻尼近似滚动阻力
        bd.angularDamping = angularDamping; // 角阻尼
        bd.bullet = bullet;                 // 防穿透（需要时可关闭以提升性能）
        this.body = world.createBody(bd);

        // 夹具：圆形
        CircleShape shape = new CircleShape();
        shape.setRadius(radiusMeters);
        try {
            FixtureDef fd = new FixtureDef();
            fd.shape = shape;
            fd.density = density;       // 影响质量
            fd.friction = friction;     // 接触摩擦
            fd.restitution = restitution; // 弹性
            this.body.createFixture(fd);
        } finally {
            shape.dispose();
        }
    }

    public void draw(ShapeRenderer renderer) {
        Vector2 p = body.getPosition();
        float x = p.x * BilliardGame.PPM;
        float y = p.y * BilliardGame.PPM;
        renderer.setColor(color);
        renderer.circle(x, y, radiusPixels);
        // 简单高光
        renderer.setColor(new Color(1f, 1f, 1f, 0.25f));
        renderer.circle(x - radiusPixels * 0.35f, y + radiusPixels * 0.35f, radiusPixels * 0.25f);
    }

    public Body getBody() { return body; }
}
