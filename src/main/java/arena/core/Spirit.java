package arena.core;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import java.util.*;

public final class Spirit extends EntityModel<EntityRenderState>{
    record Frame(int bits,float yaw){}
    private static final Map<EntityRenderState,Frame> frames=Collections.synchronizedMap(new WeakHashMap<>());
    private static final Spirit[] models=new Spirit[5];
    private static final Identifier TEX=Identifier.parse("arenacore:textures/gui/spirit.png");
    public static void remember(EntityRenderState state,int bits,float yaw){
        if(bits==0)frames.remove(state);else frames.put(state,new Frame(bits,yaw));
    }
    private Spirit(int mode){super(mesh(mode).bake(128,128));}
    private static PartDefinition mesh(int mode){
        var root=new MeshDefinition().getRoot();int id=0;
        if(mode==0){
            root.addOrReplaceChild("spine",CubeListBuilder.create().texOffs(0,0).addBox(-1,5,-12,2,23,2),PartPose.ZERO);
            for(int i=0;i<5;i++)for(int s:new int[]{-1,1})for(int j=0;j<8;j++){
                double theta=s*(j+.5)*Math.PI/8.7;
                float y=8+i*4+(float)Math.cos(theta)*1.5f;
                root.addOrReplaceChild("rib"+id++,CubeListBuilder.create().texOffs(0,0).addBox(-2.45f,-.8f,-.9f,4.9f,1.6f,1.8f),
                    PartPose.offsetAndRotation((float)Math.sin(theta)*11,y,-(float)Math.cos(theta)*11,0,-(float)theta,0));
            }
        }else if(mode==1||mode==2){
            for(int s:new int[]{-1,1})for(int i=0;i<14;i++){
                double angle=i*.202;
                float x=mode==1?(float)(s*12*Math.sin(angle+.19)):s*(5+i*2.3f);
                float z=mode==1?(float)(-12*Math.cos(angle+.19)):-6+i*.12f;
                float length=mode==1?30:24-i*.9f;
                root.addOrReplaceChild("wing"+id++,CubeListBuilder.create().texOffs(0,48).addBox(-1.9f,-length,0,3.8f,length,1.6f)
                    .texOffs(0,0).addBox(-.7f,-length-2,.35f,1.4f,length+2,1.4f),
                    PartPose.offsetAndRotation(x,mode==1?32:22+i*.9f,z,0,mode==1?(float)(-s*angle):0,mode==1?0:s*(.16f+i*.03f)));
            }
        }else if(mode==3){
            root.addOrReplaceChild("mantle",CubeListBuilder.create().texOffs(0,48).addBox(-5,6,-4,10,17,2).addBox(-5.5f,21,-4,11,4,7),PartPose.ZERO);
            for(int s:new int[]{-1,1})for(int i=0;i<4;i++)
                root.addOrReplaceChild("crest"+id++,CubeListBuilder.create().texOffs(0,48).addBox(-1,-7,-1,2,10,2),PartPose.offsetAndRotation(s*(5+i),24-i,-3,0,0,-s*.5f));
        }else{
            for(int i=0;i<5;i++)root.addOrReplaceChild("spark"+id++,CubeListBuilder.create().texOffs(0,100).addBox(-.45f,-2,-.45f,.9f,4,.9f),
                PartPose.offsetAndRotation(-6+i%2,10+i*3,4,0,0,i%2==0?.4f:-.4f));
        }
        return root;
    }
    public static void draw(EntityRenderState state,PoseStack pose,SubmitNodeCollector nodes){
        var f=frames.get(state);if(f==null||state.isInvisible)return;
        pose.pushPose();pose.mulPose(Axis.YP.rotationDegrees(-f.yaw));
        int[] flags={2,4,8,1,16};
        for(int i=0;i<5;i++)if((f.bits&flags[i])!=0){
            if(models[i]==null)models[i]=new Spirit(i);
            nodes.submitModel(models[i],state,pose,TEX,0xf000f0,OverlayTexture.NO_OVERLAY,0,null);
        }
        pose.popPose();
    }
}
