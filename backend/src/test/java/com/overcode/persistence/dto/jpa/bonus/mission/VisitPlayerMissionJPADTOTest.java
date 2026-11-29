package com.overcode.persistence.dto.jpa.bonus.mission;

import com.overcode.model.bonus.mission.VisitPlayerDailyBonusMission;
import com.overcode.model.player.Player;
import com.overcode.model.user.User;
import com.overcode.persistence.dto.jpa.PlayerJPADTO;
import com.overcode.persistence.dto.jpa.TeamJPADTO;
import com.overcode.persistence.dto.jpa.TokenJPADTO;
import com.overcode.persistence.dto.jpa.UserJPADTO;
import com.overcode.persistence.dto.jpa.bonus.UserDailyBonusJPADTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.ThrowingSupplier;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class VisitPlayerMissionJPADTOTest {

    @Test
    void mapsBuyerWhoseMissionTargetsAnOwnedPlayer() {
        assertBuyerMappingDoesNotRecurse(false);
    }

    @Test
    void mapsBuyerWhoseMissionTargetsAnOwnedPlayersTeammate() {
        assertBuyerMappingDoesNotRecurse(true);
    }

    @Test
    void preservesMissionFieldsAndCompletesOnlyForTheTargetPlayer() {
        var target = new PlayerJPADTO(10L, "Target player", 20.0, List.of());
        var dto = new VisitPlayerMissionJPADTO();
        dto.setId(200L);
        dto.setNombre("Stored mission name");
        dto.setCompleted(true);
        dto.setTargetPlayer(target);

        var mapped = (VisitPlayerDailyBonusMission) dto.aModelo();

        assertEquals(200L, mapped.getId());
        assertEquals("Stored mission name", mapped.getNombre());
        assertTrue(mapped.isCompleted());
        assertEquals(10L, mapped.getTargetPlayer().getId());
        assertEquals("Target player", mapped.getTargetPlayer().getName());
        assertNull(mapped.getTargetPlayer().getTokens());
        assertNull(mapped.getTargetPlayer().getTeam());

        var roundTrip = (VisitPlayerDailyBonusMission) DailyBonusMissionJPADTO.desdeModelo(mapped).aModelo();
        assertEquals(mapped.getId(), roundTrip.getId());
        assertEquals(mapped.getNombre(), roundTrip.getNombre());
        assertTrue(roundTrip.isCompleted());
        assertEquals(10L, roundTrip.getTargetPlayer().getId());
        assertEquals("Target player", roundTrip.getTargetPlayer().getName());

        dto.setCompleted(false);
        var pending = (VisitPlayerDailyBonusMission) dto.aModelo();
        pending.complete(new Player(99L));
        assertFalse(pending.isCompleted());
        pending.complete(new Player(10L));
        assertTrue(pending.isCompleted());
    }

    private void assertBuyerMappingDoesNotRecurse(boolean throughTeam) {
        var buyer = new UserJPADTO();
        buyer.setId(1L);
        buyer.setCreditBalance(100.0);
        var bonus = new UserDailyBonusJPADTO();
        bonus.setUser(buyer);
        buyer.setUserDailyBonusJPADTO(bonus);

        var target = new PlayerJPADTO(10L, "Target player", 20.0, List.of());
        var ownedPlayer = throughTeam
                ? new PlayerJPADTO(20L, "Owned player", 30.0, List.of())
                : target;
        var token = new TokenJPADTO(100L, buyer, ownedPlayer);
        ownedPlayer.setTokens(List.of(token));
        buyer.setTokens(List.of(token));

        if (throughTeam) {
            var team = new TeamJPADTO();
            team.setPlayers(List.of(target, ownedPlayer));
            target.setTeam(team);
            ownedPlayer.setTeam(team);
        }

        var visit = new VisitPlayerMissionJPADTO();
        visit.setTargetPlayer(target);
        var visits = new Visit3PlayersMissionJPADTO();
        visits.setSubmissions(List.of(visit));
        var mission = new BuyOrVisitMissionJPADTO();
        mission.setBuyMission(new BuyMissionJPADTO());
        mission.setVisit3PlayersMission(visits);
        bonus.setActiveMission(mission);

        var mapped = assertDoesNotThrow((ThrowingSupplier<User>) buyer::aModelo);

        assertEquals(1L, mapped.getId());
        assertEquals(100.0, mapped.getCreditBalance());
        assertEquals(1, mapped.getTokens().size());
        assertEquals(100L, mapped.getTokens().getFirst().getId());
        assertEquals(ownedPlayer.getId(), mapped.getTokens().getFirst().getPlayer().getId());
        assertSame(mapped, mapped.getTokens().getFirst().getOwner());
        assertNotNull(mapped.getUserDailyBonus().getActiveMission());
    }
}
