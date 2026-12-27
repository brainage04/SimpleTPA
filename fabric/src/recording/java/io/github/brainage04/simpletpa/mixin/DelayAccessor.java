package io.github.brainage04.simpletpa.mixin;

import io.netty.channel.Channel;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Connection.class)
public interface DelayAccessor {
    @Accessor("channel")
    Channel getChannel();
}
