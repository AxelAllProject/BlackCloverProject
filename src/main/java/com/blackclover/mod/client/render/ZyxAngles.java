package com.blackclover.mod.client.render;

import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Angles d'une orientation pour les parties de modele (vanilla et GeckoLib), tournees en Z, puis Y, puis X :
 * l'inverse exact de {@code new Quaternionf().rotationZYX(z, y, x)}.
 *
 * <p>Ne pas utiliser {@code Quaternionf.getEulerAnglesZYX} : dans JOML 1.10.5, fourni par Minecraft 1.20.1, l'angle X
 * y est faux des que l'angle Y n'est pas nul (signe errone sur un terme). Une epee tenue de cote se retournait.
 */
public final class ZyxAngles {
    private ZyxAngles() {}

    public static Vector3f of(Quaternionf rotation) {
        return of(rotation, new Vector3f());
    }

    public static Vector3f of(Quaternionf rotation, Vector3f out) {
        Matrix3f m = new Matrix3f().set(rotation);
        // M = Rz Ry Rx ; JOML range m(colonne)(ligne).
        return out.set((float) Math.atan2(m.m12, m.m22), (float) Math.asin(Mth.clamp(-m.m02, -1, 1)),
                (float) Math.atan2(m.m01, m.m00));
    }
}
