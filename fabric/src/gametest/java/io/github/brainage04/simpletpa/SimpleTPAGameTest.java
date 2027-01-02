package io.github.brainage04.simpletpa;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

public class SimpleTPAGameTest {
    @GameTest
    public void acceptFlows(final GameTestHelper helper) {
        SimpleTPAGameTests.acceptFlows(helper);
    }

    @GameTest
    public void tpaAliasAcceptFlow(final GameTestHelper helper) {
        SimpleTPAGameTests.tpaAliasAcceptFlow(helper);
    }

    @GameTest
    public void tpaTabCompletion(final GameTestHelper helper) {
        SimpleTPAGameTests.tpaTabCompletion(helper);
    }

    @GameTest
    public void requestsExpire(final GameTestHelper helper) {
        SimpleTPAGameTests.requestsExpire(helper);
    }

    @GameTest
    public void expiredRequestsAreNotAnsweredOrReused(final GameTestHelper helper) {
        SimpleTPAGameTests.expiredRequestsAreNotAnsweredOrReused(helper);
    }

    @GameTest
    public void denyFlows(final GameTestHelper helper) {
        SimpleTPAGameTests.denyFlows(helper);
    }

    @GameTest
    public void denyRemovesRequestFromOfflineSender(final GameTestHelper helper) {
        SimpleTPAGameTests.denyRemovesRequestFromOfflineSender(helper);
    }

    @GameTest
    public void namedDenyFlow(final GameTestHelper helper) {
        SimpleTPAGameTests.namedDenyFlow(helper);
    }

    @GameTest
    public void responseNeedsOneOnlineRequest(final GameTestHelper helper) {
        SimpleTPAGameTests.responseNeedsOneOnlineRequest(helper);
    }

    @GameTest
    public void instantAutoAcceptFlow(final GameTestHelper helper) {
        SimpleTPAGameTests.instantAutoAcceptFlow(helper);
    }

    @GameTest
    public void autoAcceptAnswersPendingRequest(final GameTestHelper helper) {
        SimpleTPAGameTests.autoAcceptAnswersPendingRequest(helper);
    }

    @GameTest
    public void autoAcceptWaitsForBlockedTarget(final GameTestHelper helper) {
        SimpleTPAGameTests.autoAcceptWaitsForBlockedTarget(helper);
    }

    @GameTest
    public void acceptWaitsForBlockedTarget(final GameTestHelper helper) {
        SimpleTPAGameTests.acceptWaitsForBlockedTarget(helper);
    }

    @GameTest
    public void acceptWaitsForSenderWhoCannotMove(final GameTestHelper helper) {
        SimpleTPAGameTests.acceptWaitsForSenderWhoCannotMove(helper);
    }

    @GameTest
    public void teleportsWhenNobodyFalls(final GameTestHelper helper) {
        SimpleTPAGameTests.teleportsWhenNobodyFalls(helper);
    }

    @GameTest(maxTicks = 40)
    public void sharesTheTargetsVehicle(final GameTestHelper helper) {
        SimpleTPAGameTests.sharesTheTargetsVehicle(helper);
    }

    @GameTest(maxTicks = 40)
    public void aFreeSeatNeedsNoGround(final GameTestHelper helper) {
        SimpleTPAGameTests.aFreeSeatNeedsNoGround(helper);
    }

    @GameTest(maxTicks = 40)
    public void aFullBoatNeedsGroundBesideIt(final GameTestHelper helper) {
        SimpleTPAGameTests.aFullBoatNeedsGroundBesideIt(helper);
    }

    @GameTest(maxTicks = 40)
    public void severalLinesNameTheModOnce(final GameTestHelper helper) {
        SimpleTPAGameTests.severalLinesNameTheModOnce(helper);
    }

    @GameTest(maxTicks = 40)
    public void refusesLongDrop(final GameTestHelper helper) {
        SimpleTPAGameTests.refusesLongDrop(helper);
    }

    @GameTest(maxTicks = 620)
    public void repeatLongDrop(final GameTestHelper helper) {
        SimpleTPAGameTests.repeatLongDrop(helper);
    }

    @GameTest(maxTicks = 40)
    public void arrivalFall(final GameTestHelper helper) {
        SimpleTPAGameTests.arrivalFall(helper);
    }

    @GameTest(maxTicks = 40)
    public void acceptsShortDrop(final GameTestHelper helper) {
        SimpleTPAGameTests.acceptsShortDrop(helper);
    }

    @GameTest(maxTicks = 40)
    public void teleportsBetweenDimensions(final GameTestHelper helper) {
        SimpleTPAGameTests.teleportsBetweenDimensions(helper);
    }

    @GameTest(maxTicks = 40)
    public void smallFallMultiplierAcceptsAHurtlessDrop(final GameTestHelper helper) {
        SimpleTPAGameTests.smallFallMultiplierAcceptsAHurtlessDrop(helper);
    }

    @GameTest(maxTicks = 40)
    public void resettingLandingsAndSlowFallingAcceptADrop(final GameTestHelper helper) {
        SimpleTPAGameTests.resettingLandingsAndSlowFallingAcceptADrop(helper);
    }

    @GameTest(maxTicks = 40)
    public void fallBelowResetsAndSlowFallingEdges(final GameTestHelper helper) {
        SimpleTPAGameTests.fallBelowResetsAndSlowFallingEdges(helper);
    }

    @GameTest(maxTicks = 40)
    public void blocksWithTheirOwnFallDamageAreJudgedByIt(final GameTestHelper helper) {
        SimpleTPAGameTests.blocksWithTheirOwnFallDamageAreJudgedByIt(helper);
    }

    @GameTest(maxTicks = 40)
    public void fallDamageRuleOffAcceptsADrop(final GameTestHelper helper) {
        SimpleTPAGameTests.fallDamageRuleOffAcceptsADrop(helper);
    }

    @GameTest(maxTicks = 40)
    public void voidDropRefusedWithoutFallDamage(final GameTestHelper helper) {
        SimpleTPAGameTests.voidDropRefusedWithoutFallDamage(helper);
    }

    @GameTest(maxTicks = 40)
    public void powderSnowHoldsARequesterWithoutLeatherBoots(final GameTestHelper helper) {
        SimpleTPAGameTests.powderSnowHoldsARequesterWithoutLeatherBoots(helper);
    }

    @GameTest(maxTicks = 40)
    public void infiniteLevitationSkipsTheDropCheck(final GameTestHelper helper) {
        SimpleTPAGameTests.infiniteLevitationSkipsTheDropCheck(helper);
    }

    @GameTest(maxTicks = 40)
    public void creativeSkipsLandingChecks(final GameTestHelper helper) {
        SimpleTPAGameTests.creativeSkipsLandingChecks(helper);
    }

    @GameTest(maxTicks = 40)
    public void safetyCommandShowsAndSets(final GameTestHelper helper) {
        SimpleTPAGameTests.safetyCommandShowsAndSets(helper);
    }

    @GameTest
    public void requestButtons(final GameTestHelper helper) {
        SimpleTPAGameTests.requestButtons(helper);
    }

    @GameTest
    public void namedAcceptFlow(final GameTestHelper helper) {
        SimpleTPAGameTests.namedAcceptFlow(helper);
    }

    @GameTest
    public void deepLandingsAreFound(final GameTestHelper helper) {
        SimpleTPAGameTests.deepLandingsAreFound(helper);
    }

    @GameTest
    public void tpautoAlias(final GameTestHelper helper) {
        SimpleTPAGameTests.tpautoAlias(helper);
    }

    @GameTest
    public void removeOfflinePlayer(final GameTestHelper helper) {
        SimpleTPAGameTests.removeOfflinePlayer(helper);
    }

    @GameTest
    public void whitelistNamesFollowRenames(final GameTestHelper helper) {
        SimpleTPAGameTests.whitelistNamesFollowRenames(helper);
    }

    @GameTest
    public void removePrefersOnlinePlayer(final GameTestHelper helper) {
        SimpleTPAGameTests.removePrefersOnlinePlayer(helper);
    }

    @GameTest
    public void ambiguousNameIsNotRemoved(final GameTestHelper helper) {
        SimpleTPAGameTests.ambiguousNameIsNotRemoved(helper);
    }

    @GameTest
    public void acceptAllNeedsConfirmation(final GameTestHelper helper) {
        SimpleTPAGameTests.acceptAllNeedsConfirmation(helper);
    }

    @GameTest(maxTicks = SimpleTPAGameTests.ACCEPT_ALL_EXPIRY_MAX_TICKS)
    public void acceptAllConfirmationExpires(final GameTestHelper helper) {
        SimpleTPAGameTests.acceptAllConfirmationExpires(helper);
    }

    @GameTest
    public void acceptAllTeleports(final GameTestHelper helper) {
        SimpleTPAGameTests.acceptAllTeleports(helper);
    }

    @GameTest
    public void acceptAllToggleOff(final GameTestHelper helper) {
        SimpleTPAGameTests.acceptAllToggleOff(helper);
    }

    @GameTest
    public void acceptAllWhileAutoAcceptDisabled(final GameTestHelper helper) {
        SimpleTPAGameTests.acceptAllWhileAutoAcceptDisabled(helper);
    }

    @GameTest
    public void acceptAllPersistence(final GameTestHelper helper) {
        SimpleTPAGameTests.acceptAllPersistence(helper);
    }

    @GameTest
    public void unreadableWhitelistIsNotOverwritten(final GameTestHelper helper) {
        SimpleTPAGameTests.unreadableWhitelistIsNotOverwritten(helper);
    }

    @GameTest
    public void whitelistFromPreviousVersionLoads(final GameTestHelper helper) {
        SimpleTPAGameTests.whitelistFromPreviousVersionLoads(helper);
    }

    @GameTest
    public void whitelistNotSavedBeforeLoad(final GameTestHelper helper) {
        SimpleTPAGameTests.whitelistNotSavedBeforeLoad(helper);
    }

    @GameTest
    public void missingPlayerFilesThatCannotBeRecreatedKeepValues(final GameTestHelper helper) {
        SimpleTPAGameTests.missingPlayerFilesThatCannotBeRecreatedKeepValues(helper);
    }

    @GameTest
    public void addWildcardRejected(final GameTestHelper helper) {
        SimpleTPAGameTests.addWildcardRejected(helper);
    }

    @GameTest
    public void combinedServerHelp(final GameTestHelper helper) {
        SimpleTPAGameTests.combinedServerHelp(helper);
    }

    @GameTest
    public void everyCommandAnswersInTheSharedStyle(final GameTestHelper helper) {
        SimpleTPAGameTests.everyCommandAnswersInTheSharedStyle(helper);
    }

    @GameTest
    public void configCommands(final GameTestHelper helper) {
        SimpleTPAGameTests.configCommands(helper);
    }

    @GameTest
    public void reloadReadsPlayerFiles(final GameTestHelper helper) {
        SimpleTPAGameTests.reloadReadsPlayerFiles(helper);
    }
}
