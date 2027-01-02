package io.github.brainage04.simpletpa.neoforge;

import io.github.brainage04.simpletpa.SimpleTPA;
import io.github.brainage04.simpletpa.SimpleTPAGameTests;
import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.apache.maven.artifact.versioning.ArtifactVersion;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.apache.maven.artifact.versioning.VersionRange;

/**
 * Each function needs a matching {@code data/<mod_id>/test_instance/<name>.json} in this source
 * set's resources.
 */
@EventBusSubscriber(modid = SimpleTPA.MOD_ID)
public final class NeoForgeServerGameTests {
    private NeoForgeServerGameTests() {}

    @SubscribeEvent
    public static void registerTestFunctions(final RegisterEvent event) {
        register(event, "accept_flows", SimpleTPAGameTests::acceptFlows);
        register(event, "tpa_alias_accept_flow", SimpleTPAGameTests::tpaAliasAcceptFlow);
        register(event, "tpa_tab_completion", SimpleTPAGameTests::tpaTabCompletion);
        register(event, "deny_flows", SimpleTPAGameTests::denyFlows);
        register(
                event,
                "deny_removes_request_from_offline_sender",
                SimpleTPAGameTests::denyRemovesRequestFromOfflineSender);
        register(event, "requests_expire", SimpleTPAGameTests::requestsExpire);
        register(
                event,
                "expired_requests_are_not_answered_or_reused",
                SimpleTPAGameTests::expiredRequestsAreNotAnsweredOrReused);
        register(event, "named_deny_flow", SimpleTPAGameTests::namedDenyFlow);
        register(
                event,
                "response_needs_one_online_request",
                SimpleTPAGameTests::responseNeedsOneOnlineRequest);
        register(event, "instant_auto_accept_flow", SimpleTPAGameTests::instantAutoAcceptFlow);
        register(
                event,
                "auto_accept_answers_pending_request",
                SimpleTPAGameTests::autoAcceptAnswersPendingRequest);
        register(
                event,
                "auto_accept_waits_for_blocked_target",
                SimpleTPAGameTests::autoAcceptWaitsForBlockedTarget);
        register(
                event,
                "accept_waits_for_blocked_target",
                SimpleTPAGameTests::acceptWaitsForBlockedTarget);
        register(
                event,
                "accept_waits_for_sender_who_cannot_move",
                SimpleTPAGameTests::acceptWaitsForSenderWhoCannotMove);
        register(
                event, "teleports_when_nobody_falls", SimpleTPAGameTests::teleportsWhenNobodyFalls);
        register(event, "shares_the_targets_vehicle", SimpleTPAGameTests::sharesTheTargetsVehicle);
        register(event, "a_free_seat_needs_no_ground", SimpleTPAGameTests::aFreeSeatNeedsNoGround);
        register(
                event,
                "a_full_boat_needs_ground_beside_it",
                SimpleTPAGameTests::aFullBoatNeedsGroundBesideIt);
        register(
                event,
                "several_lines_name_the_mod_once",
                SimpleTPAGameTests::severalLinesNameTheModOnce);
        register(event, "refuses_long_drop", SimpleTPAGameTests::refusesLongDrop);
        register(event, "arrival_fall", SimpleTPAGameTests::arrivalFall);
        register(event, "repeat_long_drop", SimpleTPAGameTests::repeatLongDrop);
        register(event, "accepts_short_drop", SimpleTPAGameTests::acceptsShortDrop);
        register(
                event,
                "teleports_between_dimensions",
                SimpleTPAGameTests::teleportsBetweenDimensions);
        register(
                event,
                "small_fall_multiplier_accepts_a_hurtless_drop",
                SimpleTPAGameTests::smallFallMultiplierAcceptsAHurtlessDrop);
        register(
                event,
                "resetting_landings_and_slow_falling_accept_a_drop",
                SimpleTPAGameTests::resettingLandingsAndSlowFallingAcceptADrop);
        register(
                event,
                "fall_below_resets_and_slow_falling_edges",
                SimpleTPAGameTests::fallBelowResetsAndSlowFallingEdges);
        register(
                event,
                "blocks_with_their_own_fall_damage_are_judged_by_it",
                SimpleTPAGameTests::blocksWithTheirOwnFallDamageAreJudgedByIt);
        register(
                event,
                "fall_damage_rule_off_accepts_a_drop",
                SimpleTPAGameTests::fallDamageRuleOffAcceptsADrop);
        register(
                event,
                "void_drop_refused_without_fall_damage",
                SimpleTPAGameTests::voidDropRefusedWithoutFallDamage);
        register(
                event,
                "powder_snow_holds_a_requester_without_leather_boots",
                SimpleTPAGameTests::powderSnowHoldsARequesterWithoutLeatherBoots);
        register(event, "named_accept_flow", SimpleTPAGameTests::namedAcceptFlow);
        register(event, "deep_landings_are_found", SimpleTPAGameTests::deepLandingsAreFound);
        register(
                event,
                "infinite_levitation_skips_the_drop_check",
                SimpleTPAGameTests::infiniteLevitationSkipsTheDropCheck);
        register(
                event,
                "creative_skips_landing_checks",
                SimpleTPAGameTests::creativeSkipsLandingChecks);
        register(
                event,
                "safety_command_shows_and_sets",
                SimpleTPAGameTests::safetyCommandShowsAndSets);
        register(event, "request_buttons", SimpleTPAGameTests::requestButtons);
        register(event, "tpauto_alias", SimpleTPAGameTests::tpautoAlias);
        register(event, "remove_offline_player", SimpleTPAGameTests::removeOfflinePlayer);
        register(
                event,
                "whitelist_names_follow_renames",
                SimpleTPAGameTests::whitelistNamesFollowRenames);
        register(
                event,
                "remove_prefers_online_player",
                SimpleTPAGameTests::removePrefersOnlinePlayer);
        register(
                event,
                "ambiguous_name_is_not_removed",
                SimpleTPAGameTests::ambiguousNameIsNotRemoved);
        register(
                event,
                "accept_all_needs_confirmation",
                SimpleTPAGameTests::acceptAllNeedsConfirmation);
        register(
                event,
                "accept_all_confirmation_expires",
                SimpleTPAGameTests::acceptAllConfirmationExpires);
        register(event, "accept_all_teleports", SimpleTPAGameTests::acceptAllTeleports);
        register(event, "accept_all_toggle_off", SimpleTPAGameTests::acceptAllToggleOff);
        register(
                event,
                "accept_all_while_auto_accept_disabled",
                SimpleTPAGameTests::acceptAllWhileAutoAcceptDisabled);
        register(event, "accept_all_persistence", SimpleTPAGameTests::acceptAllPersistence);
        register(
                event,
                "unreadable_whitelist_is_not_overwritten",
                SimpleTPAGameTests::unreadableWhitelistIsNotOverwritten);
        register(
                event,
                "whitelist_from_previous_version_loads",
                SimpleTPAGameTests::whitelistFromPreviousVersionLoads);
        register(
                event,
                "whitelist_not_saved_before_load",
                SimpleTPAGameTests::whitelistNotSavedBeforeLoad);
        register(
                event,
                "missing_player_files_that_cannot_be_recreated_keep_values",
                SimpleTPAGameTests::missingPlayerFilesThatCannotBeRecreatedKeepValues);
        register(event, "add_wildcard_rejected", SimpleTPAGameTests::addWildcardRejected);
        register(event, "combined_server_help", SimpleTPAGameTests::combinedServerHelp);
        register(
                event,
                "every_command_answers_in_the_shared_style",
                SimpleTPAGameTests::everyCommandAnswersInTheSharedStyle);
        register(event, "config_commands", SimpleTPAGameTests::configCommands);
        register(event, "reload_reads_player_files", SimpleTPAGameTests::reloadReadsPlayerFiles);
        register(
                event,
                "brainagelib_dependency_stops_below_next_major",
                NeoForgeServerGameTests::brainageLibDependencyStopsBelowNextMajor);
    }

    private static void brainageLibDependencyStopsBelowNextMajor(final GameTestHelper helper) {
        final VersionRange range =
                ModList.get()
                        .getModContainerById(SimpleTPA.MOD_ID)
                        .orElseThrow()
                        .getModInfo()
                        .getDependencies()
                        .stream()
                        .filter(dependency -> dependency.getModId().equals("brainagelib"))
                        .findFirst()
                        .orElseThrow()
                        .getVersionRange();
        final ArtifactVersion built =
                ModList.get()
                        .getModContainerById("brainagelib")
                        .orElseThrow()
                        .getModInfo()
                        .getVersion();
        if (!range.containsVersion(built)) {
            helper.fail("the BrainageLib range " + range + " rejects the built " + built);
        } else if (range.containsVersion(new DefaultArtifactVersion("2.0.0"))) {
            helper.fail("the BrainageLib range " + range + " accepts 2.0.0");
        } else if (range.containsVersion(new DefaultArtifactVersion("3.3.0"))) {
            helper.fail("the BrainageLib range " + range + " accepts 3.3.0 without the drop API");
        } else if (range.containsVersion(new DefaultArtifactVersion("4.0.0"))) {
            helper.fail("the BrainageLib range " + range + " accepts 4.0.0");
        } else {
            helper.succeed();
        }
    }

    private static void register(
            final RegisterEvent event, final String path, final Consumer<GameTestHelper> function) {
        event.register(
                BuiltInRegistries.TEST_FUNCTION.key(),
                Identifier.fromNamespaceAndPath(SimpleTPA.MOD_ID, path),
                () -> function);
    }
}
