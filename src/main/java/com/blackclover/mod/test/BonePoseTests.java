package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.render.BoneMarks;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animatable.model.CoreBakedGeoModel;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animatable.model.CoreGeoModel;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.Animation;
import software.bernie.geckolib.core.animation.AnimationProcessor;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.state.BoneSnapshot;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Poses posees a la main sur un rig GeckoLib ({@code client/render/BCGeoModel}) : avec le vrai processeur de GeckoLib,
 * un buste accroupi et un regard ajoutes a chaque image restent fixes au lieu de s'additionner (tete qui tournait en
 * boucle, docs/technique/TESTING.md).
 */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class BonePoseTests {
    private static final float CROUCH = -.35f, LOOK = .6f;

    private BonePoseTests() {}

    /** Soixante images d'un personnage accroupi qui regarde en bas : buste et tete gardent le meme angle. */
    @GameTest(template = "platform", batch = "bone_pose", timeoutTicks = 20)
    public static void addedPosesStayPutFrameAfterFrame(GameTestHelper h) {
        Rig fixed = new Rig();
        for (int frame = 1; frame <= 60; frame++) {
            fixed.frame(frame, true);
            h.assertTrue(Math.abs(fixed.body.getRotX() - CROUCH) < 1e-5f, "Buste accroupi stable a l'image " + frame + " : " + fixed.body.getRotX());
            h.assertTrue(Math.abs(fixed.head.getRotX() - LOOK) < 1e-5f, "Regard stable a l'image " + frame + " : " + fixed.head.getRotX());
        }
        // Temoin : sans la remise des marques, GeckoLib ne remet plus ces os au repos et les angles s'additionnent.
        Rig drifting = new Rig();
        for (int frame = 1; frame <= 60; frame++) drifting.frame(frame, false);
        h.assertTrue(drifting.body.getRotX() < 10 * CROUCH && drifting.head.getRotX() > 10 * LOOK,
                "Sans remise, le buste tourne en boucle : " + drifting.body.getRotX());
        // Une fois debout, rien ne reste du buste accroupi.
        fixed.crouching = false;
        fixed.frame(61, true);
        h.assertTrue(Math.abs(fixed.body.getRotX()) < 1e-5f, "Debout, le buste revient au repos : " + fixed.body.getRotX());
        h.succeed();
    }

    /** Rig minimal (racine, buste, tete) anime par le processeur de GeckoLib, sans controleur ni rendu. */
    private static final class Rig implements GeoAnimatable, CoreGeoModel<Rig>, CoreBakedGeoModel {
        final Bone root = new Bone("root", null), body = new Bone("body", root), head = new Bone("head", body);
        final AnimationProcessor<Rig> processor = new AnimationProcessor<>(this);
        final AnimatableManager<Rig> manager = new AnimatableManager<>(this);
        boolean crouching = true;

        Rig() {
            processor.setActiveModel(this);
        }

        /** Une image : ce que fait BCGeoModel.handleAnimations, puis les poses ajoutees de setCustomAnimations. */
        void frame(int frame, boolean release) {
            if (release) BoneMarks.release(processor);
            processor.tickAnimation(this, this, manager, frame, new AnimationState<>(this, 0, 0, 0, false), false);
            if (crouching) body.setRotX(body.getRotX() + CROUCH);
            head.setRotX(head.getRotX() + LOOK);
        }

        @Override public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {}
        @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return null; }
        @Override public double getTick(Object object) { return 0; }
        @Override public CoreBakedGeoModel getBakedGeoModel(String location) { return this; }
        @Override public AnimationProcessor<Rig> getAnimationProcessor() { return processor; }
        @Override public Animation getAnimation(Rig animatable, String name) { return null; }
        @Override public void handleAnimations(Rig animatable, long instanceId, AnimationState<Rig> state) {}
        @Override public List<? extends CoreGeoBone> getBones() { return List.of(root); }
        @Override public Optional<? extends CoreGeoBone> getBone(String name) {
            return root.getName().equals(name) ? Optional.of(root) : Optional.ofNullable(searchForChildBone(root, name));
        }
    }

    private static final class Bone implements CoreGeoBone {
        private final String name;
        private final Bone parent;
        private final List<Bone> children = new ArrayList<>();
        private float rotX, rotY, rotZ, posX, posY, posZ, scaleX = 1, scaleY = 1, scaleZ = 1, pivotX, pivotY, pivotZ;
        private boolean hidden, childrenHidden, rotChanged, posChanged, scaleChanged;
        private BoneSnapshot initial;

        Bone(String name, Bone parent) {
            this.name = name;
            this.parent = parent;
            if (parent != null) parent.children.add(this);
            saveInitialSnapshot();
        }

        @Override public String getName() { return name; }
        @Override public CoreGeoBone getParent() { return parent; }
        @Override public float getRotX() { return rotX; }
        @Override public float getRotY() { return rotY; }
        @Override public float getRotZ() { return rotZ; }
        @Override public float getPosX() { return posX; }
        @Override public float getPosY() { return posY; }
        @Override public float getPosZ() { return posZ; }
        @Override public float getScaleX() { return scaleX; }
        @Override public float getScaleY() { return scaleY; }
        @Override public float getScaleZ() { return scaleZ; }
        @Override public void setRotX(float v) { rotX = v; markRotationAsChanged(); }
        @Override public void setRotY(float v) { rotY = v; markRotationAsChanged(); }
        @Override public void setRotZ(float v) { rotZ = v; markRotationAsChanged(); }
        @Override public void setPosX(float v) { posX = v; markPositionAsChanged(); }
        @Override public void setPosY(float v) { posY = v; markPositionAsChanged(); }
        @Override public void setPosZ(float v) { posZ = v; markPositionAsChanged(); }
        @Override public void setScaleX(float v) { scaleX = v; markScaleAsChanged(); }
        @Override public void setScaleY(float v) { scaleY = v; markScaleAsChanged(); }
        @Override public void setScaleZ(float v) { scaleZ = v; markScaleAsChanged(); }
        @Override public void setPivotX(float v) { pivotX = v; }
        @Override public void setPivotY(float v) { pivotY = v; }
        @Override public void setPivotZ(float v) { pivotZ = v; }
        @Override public float getPivotX() { return pivotX; }
        @Override public float getPivotY() { return pivotY; }
        @Override public float getPivotZ() { return pivotZ; }
        @Override public boolean isHidden() { return hidden; }
        @Override public boolean isHidingChildren() { return childrenHidden; }
        @Override public void setHidden(boolean v) { hidden = v; }
        @Override public void setChildrenHidden(boolean v) { childrenHidden = v; }
        @Override public void saveInitialSnapshot() { if (initial == null) initial = new BoneSnapshot(this); }
        @Override public void markScaleAsChanged() { scaleChanged = true; }
        @Override public void markRotationAsChanged() { rotChanged = true; }
        @Override public void markPositionAsChanged() { posChanged = true; }
        @Override public boolean hasScaleChanged() { return scaleChanged; }
        @Override public boolean hasRotationChanged() { return rotChanged; }
        @Override public boolean hasPositionChanged() { return posChanged; }
        @Override public void resetStateChanges() { rotChanged = posChanged = scaleChanged = false; }
        @Override public BoneSnapshot getInitialSnapshot() { return initial; }
        @Override public List<? extends CoreGeoBone> getChildBones() { return children; }
    }
}
