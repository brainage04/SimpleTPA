package io.github.brainage04.simpletpa.command.core;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.github.brainage04.brainagelib.help.HelpPage;
import io.github.brainage04.simpletpa.SimpleTPA;
import io.github.brainage04.simpletpa.command.SimpleTPAConfigCommand;
import io.github.brainage04.simpletpa.command.TPAutoAcceptCommand;
import io.github.brainage04.simpletpa.command.TPRequestCommand;
import io.github.brainage04.simpletpa.command.TPResponseCommand;
import io.github.brainage04.simpletpa.command.TPSafetyCommand;
import io.github.brainage04.simpletpa.data.InstantTpaWhitelist;
import java.util.List;
import java.util.function.Function;
import java.util.function.ToIntBiFunction;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.server.level.ServerPlayer;

public final class ModCommands {
    private ModCommands() {}

    public static void register(final CommandDispatcher<CommandSourceStack> dispatcher) {
        for (TPResponseCommand.EnumResponse response : TPResponseCommand.EnumResponse.values()) {
            dispatcher.register(
                    literal(response.command())
                            .executes(
                                    context ->
                                            TPResponseCommand.respond(
                                                    context.getSource(), response))
                            .then(
                                    name(
                                            TPResponseCommand::senderNames,
                                            (source, player) ->
                                                    TPResponseCommand.respond(
                                                            source, player, response))));
        }

        final LiteralCommandNode<CommandSourceStack> tpa =
                dispatcher.register(literal("tpa").then(player(TPRequestCommand::execute)));

        // Legacy name kept for existing users; redirects into /tpa's argument tree so it parses,
        // suggests and executes identically.
        dispatcher.register(literal("tprequest").redirect(tpa));

        final Command<CommandSourceStack> acceptAll =
                context -> TPAutoAcceptCommand.acceptAll(context.getSource());
        final LiteralCommandNode<CommandSourceStack> tpautoaccept =
                dispatcher.register(
                        literal("tpautoaccept")
                                .executes(acceptAll)
                                .then(
                                        literal(InstantTpaWhitelist.ACCEPT_ALL_MARKER)
                                                .executes(acceptAll))
                                .then(
                                        literal("list")
                                                .executes(
                                                        context ->
                                                                TPAutoAcceptCommand.list(
                                                                        context.getSource())))
                                .then(literal("add").then(player(TPAutoAcceptCommand::add)))
                                .then(
                                        literal("remove")
                                                .then(
                                                        name(
                                                                ModCommands::whitelistedNames,
                                                                TPAutoAcceptCommand::remove)))
                                .then(
                                        literal("clear")
                                                .executes(
                                                        context ->
                                                                TPAutoAcceptCommand.clear(
                                                                        context.getSource()))));

        // Short alias. A redirect alone does not run when nothing follows the literal, so the
        // bare /tpauto form gets its own executes; everything after it goes through /tpautoaccept.
        dispatcher.register(literal("tpauto").executes(acceptAll).redirect(tpautoaccept));

        dispatcher.register(
                literal("tpasafety")
                        .executes(context -> TPSafetyCommand.show(context.getSource()))
                        .then(
                                literal("on")
                                        .executes(
                                                context ->
                                                        TPSafetyCommand.set(
                                                                context.getSource(), true)))
                        .then(
                                literal("off")
                                        .executes(
                                                context ->
                                                        TPSafetyCommand.set(
                                                                context.getSource(), false))));

        dispatcher.register(literal("simpletpa").then(SimpleTPAConfigCommand.node()));

        HelpPage.create(SimpleTPA.FEEDBACK, "simpletpa")
                .command("/tpa <player>", "ask to teleport to someone", "/tprequest does the same.")
                .command("/tpaccept [player]", "accept a request to you")
                .command("/tpdeny [player]", "deny a request to you")
                .command(
                        "/tpautoaccept <list|add|remove|clear>",
                        "players you trust",
                        "Requests from these players are accepted at once. /tpauto does the same.")
                .command(
                        "/tpautoaccept *",
                        "accept requests from everyone",
                        "Run it twice to confirm, and again to turn it off.")
                .command(
                        "/tpasafety [on|off]",
                        "wait when the target is up high",
                        "Repeat /tpa after a long drop warning to go anyway if the player accepts automatically.")
                .operatorCommand(
                        "/simpletpa config",
                        "show or change the settings",
                        "Use enable, disable or toggle with Auto Accept, Landing Checks or Reset Fall.")
                .operatorCommand(
                        "/simpletpa config reload",
                        "re-read the settings files",
                        "simpletpa.json and the two files with the players' choices.")
                .register(dispatcher);
    }

    private static List<String> whitelistedNames(final ServerPlayer owner) {
        return owner == null ? List.of() : InstantTpaWhitelist.removalArguments(owner);
    }

    /**
     * A player name or UUID read as plain text: unlike an entity selector it can name an offline
     * player, and it reads a name such as {@code @r} as that name.
     */
    private static RequiredArgumentBuilder<CommandSourceStack, String> name(
            final Function<ServerPlayer, List<String>> suggestions,
            final ToIntBiFunction<CommandSourceStack, String> command) {
        return argument("name", StringArgument.greedyString())
                .suggests(
                        SuggestionProviders.serverOnly(
                                (server, context, builder) ->
                                        SuggestionContext.suggest(
                                                suggestions.apply(
                                                        context.getSource().entity()
                                                                        instanceof
                                                                        ServerPlayer player
                                                                ? player
                                                                : null),
                                                builder)))
                .executes(
                        context ->
                                command.applyAsInt(
                                        context.getSource(),
                                        StringArgument.getString(context, "name")));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, EntitySelector> player(
            final ToIntBiFunction<CommandSourceStack, ServerPlayer> command) {
        return argument("name", EntityArgument.player())
                .executes(
                        context ->
                                command.applyAsInt(
                                        context.getSource(),
                                        EntityArgument.getPlayer(context, "name")));
    }
}
