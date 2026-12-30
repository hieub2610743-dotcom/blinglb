package com.smp.forge.server;

public class HotSpot {
    public final int index;
    public final int face; // 0 = mặt trước, 1 = mặt sau
    public final float nx; // tọa độ chuẩn hóa 0..1 trong khung đe
    public final float ny;
    public final float radius;
    public final int lifetimeMs;
    public boolean hit = false;
    public boolean expired = false;
    public float score = 0f;

    public HotSpot(int index, int face, float nx, float ny, float radius, int lifetimeMs) {
        this.index = index;
        this.face = face;
        this.nx = nx;
        this.ny = ny;
        this.radius = radius;
        this.lifetimeMs = lifetimeMs;
    }
}
