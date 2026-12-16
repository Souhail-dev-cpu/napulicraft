package dev.napuli.client;

import dev.napuli.VehicleCabin;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.PartDefinition;

import static dev.napuli.client.CityVehicleRenderer.*;

/** Box-bodied rescue van. The animated mesh shares the server vehicle's cabin dimensions. */
final class AmbulanceModel {
    private static final String[] NUMBER = {"010 010 111", "110 110 101", "010 010 111",
            "010 010 101", "111 111 111"};

    static void build(PartDefinition root) {
        double half = VehicleCabin.AMBULANCE.width() / 2;
        box(root, METAL, -half, .22, -2.18, 2 * half, .14, 4.36);
        box(root, FLOOR, -.98, .36, -2.21, 1.96, .18, 4.29);
        box(root, PAINT, -.98, .54, 1.36, 1.96, .62, .83);
        box(root, RUBBER, -.96, .44, 2.16, 1.92, .17, .14);
        box(root, METAL, -.59, .66, 2.19, 1.18, .34, .075);
        for (int row = 0; row < 3; row++) box(root, RUBBER, -.54, .71 + row * .087, 2.26, 1.08, .045, .03);
        box(root, LAMP, -.24, .45, 2.30, .48, .105, .018);
        box(root, GLASS, -.91, 1.15, 1.33, 1.82, .69, .08);
        box(root, PAINT, -1.02, 1.85, .55, 2.04, .18, .86);
        box(root, RUBBER, -.82, 1.12, .98, 1.64, .13, .30);

        box(root, PAINT, -half, 2.27, -2.25, 2 * half, .15, 2.95);
        box(root, PAINT, -.97, 2.42, -2.14, 1.94, .08, 2.78);
        box(root, PAINT, -.99, 2.02, .58, 1.98, .29, .13);
        box(root, RUBBER, -.99, .35, -2.30, 1.98, .16, .14);
        box(root, LAMP, -.26, .53, -2.313, .52, .11, .015);
        var lamps = root.addOrReplaceChild("lamps", CubeListBuilder.create(), PartPose.ZERO);
        for (int side = -1; side <= 1; side += 2) {
            double x = side < 0 ? -half : half - .09;
            box(root, PAINT, x, .53, -2.21, .09, 1.75, 2.83);
            box(root, PAINT, x, .54, .60, .09, .66, 1.24);
            box(root, GLASS, x, 1.20, .64, .055, .65, .71);
            for (double z : new double[]{.6, 1.36}) box(root, PAINT, x, 1.17, z, .10, .72, .065);
            box(root, RUBBER, x, .52, -2.11, .10, .12, 4.16);
            double trim = side < 0 ? x - .012 : half;
            for (double z = -2.11; z < 2; z += 1.4) box(root, AMBER, trim, .88, z, .012, .18, Math.min(1.4, 2.02-z));
            for (double z = -2.08; z < .5; z += 1.31) box(root, AMBER, trim, 2.15, z, .012, .06, 1.31);
            box(root, METAL, trim, 1.20, .71, .035, .047, .19);
            box(root, RUBBER, side < 0 ? -1.21 : 1.04, 1.33, 1.20, .17, .16, .19);
            box(lamps, LAMP, side < 0 ? -.92 : .58, .77, 2.19, .34, .21, .052);
            box(root, AMBER, side < 0 ? -.91 : .59, .68, 2.19, .32, .073, .045);
            box(root, RED, side < 0 ? -.99 : .85, .74, -2.30, .14, .35, .038);
            sign(root, side, trim, -1.25);
            rearDoor(root, side);
            seat(root, side * .48);
            for (int axle = 0; axle < 2; axle++) wheel(root, side, axle);
        }
        // Stretcher and bench inside the back doors.
        box(root, METAL, -.77, .44, -2.06, .52, .39, 1.88);
        box(root, FABRIC, -.83, .83, -2.12, .65, .115, 2.03);
        box(root, LAMP, -.78, .95, -.59, .56, .09, .36);
        box(root, FABRIC, .58, .77, -1.95, .37, .13, 1.73);
        box(root, METAL, -.61, 2.50, .14, 1.22, .06, .32);
        for (int side : new int[]{-1, 1}) {
            var beacon = root.addOrReplaceChild("beacon" + side, CubeListBuilder.create(), PartPose.ZERO);
            box(beacon, BLUE, side < 0 ? -.59 : .34, 2.56, .15, .25, .075, .30);
            box(beacon, BLUE, side < 0 ? -.87 : .66, 2.42, -2.13, .21, .09, .12);
            box(root, METAL, side < 0 ? -.61 : .32, 2.55, .14, .29, .035, .33);
        }
    }

    private static void sign(PartDefinition root, int side, double x, double z) {
        double border = x + (side < 0 ? -.009 : .014);
        box(root, BLUE, border, 1.36, z - side * .46 - .03, .014, .47, .12);
        box(root, BLUE, border, 1.53, z - side * .46 - .17, .014, .12, .40);
        double step = .052;
        for (int row = 0; row < NUMBER.length; row++) {
            for (int column = 0; column < NUMBER[row].length(); column++) {
                if (NUMBER[row].charAt(column) == '1')
                    box(root, BLUE, border, 1.44 + (4 - row) * step, z + side * column * step, .014, step, step);
            }
        }
    }

    private static void rearDoor(PartDefinition root, int side) {
        var door = root.addOrReplaceChild("rear" + side, CubeListBuilder.create(), PartPose.offset(-side * 16f, 0, 35.8f));
        double x = side < 0 ? .02 : -.98;
        box(door, PAINT, x, .54, -.04, .95, .88, .07);
        box(door, GLASS, x + .08, 1.42, -.055, .79, .53, .035);
        box(door, PAINT, x, 1.95, -.04, .95, .31, .07);
        for (double edge : new double[]{x, x + .87}) box(door, PAINT, edge, 1.42, -.04, .08, .53, .07);
        box(door, AMBER, x, .88, -.055, .95, .18, .018);
        box(door, METAL, side < 0 ? .7 : -.83, 1.18, -.07, .13, .045, .02);
    }

    private static void seat(PartDefinition root, double x) {
        box(root, METAL, x - .20, .47, .53, .40, .19, .53);
        box(root, FABRIC, x - .24, .66, .47, .48, .13, .58);
        box(root, FABRIC, x - .24, .76, .46, .48, .62, .13);
        box(root, FABRIC, x - .14, 1.38, .44, .28, .17, .18);
    }

    private static void wheel(PartDefinition root, int side, int axle) {
        var wheel = root.addOrReplaceChild("wheel" + side + axle, CubeListBuilder.create(),
                PartPose.offset(-side * 14.85f, 18.5f, axle == 0 ? -22f : 23f));
        wheel.addOrReplaceChild("tire", CubeListBuilder.create().texOffs(0,128)
                .addBox(-2.2f, -4.25f, -5.7f, 4.4f, 8.5f, 11.4f)
                .addBox(-2.2f, -5.7f, -4.25f, 4.4f, 11.4f, 8.5f), PartPose.ZERO);
        wheel.addOrReplaceChild("hub", CubeListBuilder.create().texOffs(0,256)
                .addBox(side < 0 ? 2.2f : -2.55f, -3.1f, -3.1f, .35f, 6.2f, 6.2f), PartPose.ZERO);
    }

    static void pose(ModelPart root, State state) {
        root.getChild("lamps").visible = true;
        int flash = Math.floorMod((int) state.ageInTicks, 24);
        for (int side : new int[]{-1, 1}) {
            root.getChild("beacon" + side).visible = !state.siren || (side < 0 ? flash < 8 : flash >= 12 && flash < 20);
            root.getChild("rear" + side).yRot = side * state.doors * 1.15f;
            for (int axle = 0; axle < 2; axle++) {
                var wheel = root.getChild("wheel" + side + axle);
                wheel.xRot = state.rotation;
                wheel.yRot = axle == 0 ? state.steering : 0;
            }
        }
    }

    private AmbulanceModel() {}
}
