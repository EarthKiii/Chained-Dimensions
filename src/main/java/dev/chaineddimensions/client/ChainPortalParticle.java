package dev.chaineddimensions.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.PortalParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.ColorParticleOption;

/** The vanilla portal particle (drifting into the portal), in a colour of the portal's key. */
public class ChainPortalParticle extends PortalParticle {
    protected ChainPortalParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz,
                                  ColorParticleOption color, SpriteSet sprites) {
        super(level, x, y, z, dx, dy, dz);
        float shade = random.nextFloat() * 0.35F + 0.65F;
        this.rCol = color.getRed() * shade;
        this.gCol = color.getGreen() * shade;
        this.bCol = color.getBlue() * shade;
        pickSprite(sprites);
    }

    public record Provider(SpriteSet sprites) implements ParticleProvider<ColorParticleOption> {
        @Override
        public Particle createParticle(ColorParticleOption color, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
            return new ChainPortalParticle(level, x, y, z, dx, dy, dz, color, sprites);
        }
    }
}
