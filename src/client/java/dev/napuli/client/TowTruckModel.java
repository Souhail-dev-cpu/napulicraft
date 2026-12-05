package dev.napuli.client;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.PartDefinition;

import static dev.napuli.client.CityVehicleRenderer.*;

/** A two-seat recovery cab with a ribbed deck, winch, warning lights and folding approach rails. */
final class TowTruckModel {
    private static final double WHEEL_RADIUS = .41;
    private static final double WHEEL_TRACK = .94;
    private static final double DECK_HEIGHT = .88;
    private static final double RAMP_RUN = 2.8;
    private static final float RAMP_ANGLE = (float) -Math.atan2(DECK_HEIGHT, RAMP_RUN);
    private static final double[] AXLES = {2.13, -1.77};

    static void build(PartDefinition root) {
        for (double x : new double[]{-.61, .43}) box(root, METAL, x, .36, -3.2, .18, .24, 6.4);
        for (double z : AXLES) box(root, METAL, -.96, .34, z - .09, 1.92, .16, .18);
        box(root, PAINT, -1.08, .58, 1.07, 2.16, .60, 2.1);
        box(root, PAINT, -1.11, 2.32, 1.15, 2.22, .16, 1.86);
        box(root, PAINT, -1.11, 1.15, 1.05, 2.22, 1.20, .13);
        box(root, GLASS, -.96, 1.39, 2.89, 1.92, .91, .08);
        box(root, METAL, -.59, .67, 3.17, 1.18, .35, .08);
        for (int row = 0; row < 3; row++) box(root, RUBBER, -.53, .71 + row * .08, 3.25, 1.06, .04, .025);
        box(root, RUBBER, -1.09, .43, 3.12, 2.18, .14, .12);
        box(root, LAMP, -.28, .52, 3.24, .56, .10, .018);
        box(root, METAL, -.32, 2.48, 1.65, .64, .07, .40);
        box(root, AMBER, -.33, 2.55, 1.67, .66, .18, .36);
        box(root, AMBER, -.91, 2.49, 1.71, .24, .14, .27);
        box(root, AMBER, .67, 2.49, 1.71, .24, .14, .27);
        box(root, FLOOR, -1.09, DECK_HEIGHT - .18, -3.2, 2.18, .18, 4.38);
        box(root, RUBBER, -1.09, .45, -3.21, 2.18, .16, .12);
        box(root, METAL, -.37, .88, .91, .74, .22, .34);
        box(root, RUBBER, -.22, .97, .81, .44, .12, .17);
        var lamps = root.addOrReplaceChild("headlights", CubeListBuilder.create(), PartPose.ZERO);
        var rails = CubeListBuilder.create();
        float rampLength = (float) (Math.hypot(DECK_HEIGHT, RAMP_RUN) * 16);
        for (int side : new int[]{-1, 1}) {
            double x = side < 0 ? -1.10 : 1.01;
            box(root, PAINT, x, 1.12, 1.14, .09, .32, 1.83);
            box(root, GLASS, x, 1.44, 1.33, .05, .80, 1.51);
            box(root, PAINT, x, 1.40, 2.83, .09, .93, .12);
            box(root, RUBBER, side < 0 ? -1.22 : 1.04, 1.57, 2.73, .18, .19, .23);
            box(root, METAL, x, .71, 1.25, .10, .06, 1.03);
            box(root, LAMP, side < 0 ? -.98 : .64, .83, 3.18, .34, .18, .05);
            box(lamps, LAMP, side < 0 ? -.98 : .64, .83, 3.23, .34, .18, .028);
            box(root, RED, side < 0 ? -.98 : .78, .65, -3.23, .20, .17, .05);
            box(root, METAL, x, .86, -3.09, .09, .17, 4.07);
            for (double z : new double[]{-2.85, -1.87, -.89, .09}) box(root, AMBER, x, .72, z, .09, .075, .23);
            for (int row = 0; row < 14; row++) box(root, METAL, side * .56 - .24, .88, -3.12 + row * .29, .48, .016, .06);
            float railX = side * 9.12f - 3.68f;
            rails.texOffs(0, 256).addBox(railX, 0, 0, 7.36f, 1.2f, rampLength);
            for (int rung = 1; rung <= 9; rung++) {
                rails.texOffs(256, 256).addBox(railX + .3f, -.3f, rampLength * rung / 10, 6.76f, .3f, 1.15f);
            }
            double tireEdge = side < 0 ? -1.17 : .86;
            box(root, PAINT, tireEdge, .83, 1.59, .31, .12, 1.08);
            box(root, PAINT, tireEdge, .62, 1.54, .31, .21, .14);
            box(root, PAINT, tireEdge, .62, 2.58, .31, .21, .14);
            box(root, RUBBER, tireEdge, .22, -2.31, .31, .48, .08);
            for (int axle = 0; axle < AXLES.length; axle++) wheel(root, side, axle);
        }
        root.addOrReplaceChild("ramps", rails, pivot(0, DECK_HEIGHT, -3.2));
    }

    private static PartPose pivot(double x, double y, double z) {
        return PartPose.offset((float)(-x * 16), (float)(24 - y * 16), (float)(-z * 16));
    }

    private static void wheel(PartDefinition root, int side, int axle) {
        var knuckle = root.addOrReplaceChild("wheel" + side + "_" + axle, CubeListBuilder.create(),
                pivot(side * WHEEL_TRACK, .4, AXLES[axle]));
        // The spinning mesh is in axle-local model coordinates. A chassis-relative box would orbit the axle.
        float radius = (float)(WHEEL_RADIUS * 16);
        float halfWidth = 3;
        var tire = CubeListBuilder.create().texOffs(0, 128);
        wheelProfile(tire, -halfWidth, radius, 2 * halfWidth);
        tire.texOffs(0, 256);
        wheelProfile(tire, side < 0 ? halfWidth : -halfWidth - .55f, radius * .62f, .55f);
        tire.texOffs(256, 256);
        wheelProfile(tire, side < 0 ? halfWidth + .55f : -halfWidth - .85f, radius * .29f, .30f);
        float hubFace = side < 0 ? halfWidth + .55f : -halfWidth - .75f;
        for (int bolt = 0; bolt < 4; bolt++) {
            double angle = Math.PI * bolt / 2;
            float y = (float)(2.4 * Math.cos(angle));
            float z = (float)(2.4 * Math.sin(angle));
            tire.texOffs(0, 256).addBox(hubFace, y - .28f, z - .28f, .20f, .56f, .56f);
        }
        knuckle.addOrReplaceChild("rolling", tire, PartPose.ZERO);
    }

    private static void wheelProfile(CubeListBuilder mesh, float x, float r, float width) {
        float broad = .965f * r, diagonal = .70f * r, tip = .25f * r;
        mesh.addBox(x, -tip, -broad, width, 2 * tip, 2 * broad)
            .addBox(x, -diagonal, -diagonal, width, diagonal - tip, 2 * diagonal)
            .addBox(x, tip, -diagonal, width, diagonal - tip, 2 * diagonal)
            .addBox(x, -broad, -tip, width, broad - diagonal, 2 * tip)
            .addBox(x, diagonal, -tip, width, broad - diagonal, 2 * tip);
    }

    static void pose(ModelPart root, CityVehicleRenderer.State state) {
        root.getChild("ramps").visible = state.winch >= 0 && state.winch < .999f;
        root.getChild("ramps").xRot = RAMP_ANGLE;
        root.getChild("headlights").visible = state.headlights;
        for (int side : new int[]{-1, 1}) for (int axle = 0; axle < AXLES.length; axle++) {
            var wheel = root.getChild("wheel" + side + "_" + axle);
            wheel.yRot = axle == 0 ? state.steering : 0;
            wheel.getChild("rolling").xRot = state.walkAnimationPos / (float)(4 * WHEEL_RADIUS);
        }
    }

    private TowTruckModel() {}
}
