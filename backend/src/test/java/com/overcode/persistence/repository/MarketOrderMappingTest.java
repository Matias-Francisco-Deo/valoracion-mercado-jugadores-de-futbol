package com.overcode.persistence.repository;

import com.overcode.model.bonus.UserDailyBonus;
import com.overcode.model.market.orden.Orden;
import com.overcode.model.market.orden.OrdenDeVenta;
import com.overcode.model.market.orden.OrderStatus;
import com.overcode.model.market.transaction.TransaccionFinanciera;
import com.overcode.model.market.transaction.TransactionType;
import com.overcode.model.user.User;
import com.overcode.persistence.dto.jpa.OrdenDeVentaJPADTO;
import com.overcode.persistence.dto.jpa.PlayerJPADTO;
import com.overcode.persistence.dto.jpa.TokenJPADTO;
import com.overcode.persistence.dto.jpa.UserJPADTO;
import com.overcode.persistence.repository.dao.jpa.SellOrderDAOJPA;
import com.overcode.persistence.repository.impl.OrdenDeCompraRepositoryImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MarketOrderMappingTest {
    @Test
    void contextualMappingReusesSellerAndPreservesOrderFields() {
        User seller = new User(2L);
        UserJPADTO storedSeller = UserJPADTO.desdeModelo(new User(2L, "seller", "seller@test.com", "pass", 10.0, List.of(), new UserDailyBonus()));
        PlayerJPADTO player = new PlayerJPADTO(10L, "Player", 20.0, List.of());
        Instant createdAt = Instant.parse("2026-11-13T10:00:00Z");
        var dto = new OrdenDeVentaJPADTO(1L, storedSeller, player, new TokenJPADTO(101L, null, player),
                15.0, OrderStatus.CANCELLED, createdAt);

        var order = dto.aModelo(seller);

        assertSame(seller, order.getOwner());
        assertEquals(1L, order.getId());
        assertEquals(10L, order.getPlayer().getId());
        assertEquals(101L, order.getToken().getId());
        assertEquals(15.0, order.getPrice());
        assertEquals(OrderStatus.CANCELLED, order.getStatus());
        assertEquals(createdAt, order.getCreatedAt());
        var originalMapping = dto.aModelo();
        assertEquals(seller.getId(), originalMapping.getOwner().getId());
        assertNotSame(seller, originalMapping.getOwner());
    }

    @Test
    void purchaseMappingBuildsLightweightPlayerWithoutTraversingRelations() {
        User seller = new User(2L);
        UserJPADTO storedSeller = mock(UserJPADTO.class);
        PlayerJPADTO player = mock(PlayerJPADTO.class);
        when(player.getId()).thenReturn(10L);
        when(player.getExternalId()).thenReturn(500L);
        when(player.getName()).thenReturn("Player");
        when(player.getCurrentPrice()).thenReturn(20.5);
        TokenJPADTO token = mock(TokenJPADTO.class);
        when(token.getId()).thenReturn(101L);
        Instant createdAt = Instant.parse("2026-11-13T10:00:00Z");
        var dto = new OrdenDeVentaJPADTO(1L, storedSeller, player, token, 15.0, OrderStatus.OPEN, createdAt);

        var order = dto.aModelo(seller);

        verify(player).getId();
        verify(player).getExternalId();
        verify(player).getName();
        verify(player).getCurrentPrice();
        verify(token).getId();
        verifyNoMoreInteractions(player, token);
        verifyNoInteractions(storedSeller);

        assertSame(seller, order.getOwner());
        assertSame(order.getPlayer(), order.getToken().getPlayer());
        assertEquals(1L, order.getId());
        assertEquals(15.0, order.getPrice());
        assertEquals(OrderStatus.OPEN, order.getStatus());
        assertEquals(createdAt, order.getCreatedAt());
        assertEquals(101L, order.getToken().getId());

        var mappedPlayer = order.getPlayer();
        assertEquals(10L, mappedPlayer.getId());
        assertEquals(500L, mappedPlayer.getExternalId());
        assertEquals("Player", mappedPlayer.getName());
        assertEquals(20.5, mappedPlayer.getCurrentPrice());
        assertNotNull(mappedPlayer.getTokens());
        assertTrue(mappedPlayer.getTokens().isEmpty());
        assertNull(mappedPlayer.getTeam());
        assertNull(mappedPlayer.getPlayerGameData());

        var transaction = new TransaccionFinanciera(seller, mappedPlayer, TransactionType.SELL, 1);
        assertEquals(20.5, transaction.getUnitPrice());
    }

    @Test
    void repositoryRequestsOnlyNeededOrdersAndSharesSellerInstance() {
        SellOrderDAOJPA dao = mock(SellOrderDAOJPA.class);
        UserJPADTO seller = UserJPADTO.desdeModelo(new User(2L, "seller", "seller@test.com", "pass", 10.0, List.of(), new UserDailyBonus()));
        UserJPADTO otherSeller = UserJPADTO.desdeModelo(new User(3L, "other", "other@test.com", "pass", 10.0, List.of(), new UserDailyBonus()));
        PlayerJPADTO player = new PlayerJPADTO(10L, "Player", 20.0, List.of());
        var first = new OrdenDeVentaJPADTO(1L, seller, player, new TokenJPADTO(101L, null, player),
                20.0, OrderStatus.OPEN, Instant.now());
        var second = new OrdenDeVentaJPADTO(2L, otherSeller, player, new TokenJPADTO(102L, null, player),
                20.0, OrderStatus.OPEN, Instant.now());
        UserJPADTO sameSellerOtherDto = UserJPADTO.desdeModelo(new User(2L, "seller", "seller@test.com", "pass", 10.0, List.of(), new UserDailyBonus()));
        var third = new OrdenDeVentaJPADTO(3L, sameSellerOtherDto, player, new TokenJPADTO(103L, null, player),
                20.0, OrderStatus.OPEN, Instant.now());
        when(dao.findOpenSellOrders(
                10L, OrderStatus.OPEN, 1L, PageRequest.of(0, 3))).thenReturn(List.of(first, second, third));

        List<OrdenDeVenta> selected = new OrdenDeCompraRepositoryImpl(dao).findOpenSellOrders(10L, 1L, 3);

        assertEquals(List.of(1L, 2L, 3L), selected.stream().map(Orden::getId).toList());
        assertSame(selected.get(0).getOwner(), selected.get(2).getOwner());
        assertNotSame(selected.get(0).getOwner(), selected.get(1).getOwner());
        assertEquals(2L, selected.get(0).getOwner().getId());
        assertEquals(3L, selected.get(1).getOwner().getId());
        assertTrue(selected.stream().allMatch(o -> o.getPlayer().getTokens().isEmpty()));
        verify(dao).findOpenSellOrders(
                10L, OrderStatus.OPEN, 1L, PageRequest.of(0, 3));
        verifyNoMoreInteractions(dao);
    }

    @Test
    void repositoryUsesIndependentSellerCachePerCall() {
        SellOrderDAOJPA dao = mock(SellOrderDAOJPA.class);
        UserJPADTO seller = UserJPADTO.desdeModelo(new User(2L, "seller", "seller@test.com", "pass", 10.0, List.of(), new UserDailyBonus()));
        PlayerJPADTO player = new PlayerJPADTO(10L, "Player", 20.0, List.of());
        var order = new OrdenDeVentaJPADTO(1L, seller, player, new TokenJPADTO(101L, null, player),
                20.0, OrderStatus.OPEN, Instant.now());
        when(dao.findOpenSellOrders(
                10L, OrderStatus.OPEN, 1L, PageRequest.of(0, 1))).thenReturn(List.of(order));
        var repository = new OrdenDeCompraRepositoryImpl(dao);

        User firstCallSeller = repository.findOpenSellOrders(10L, 1L, 1).getFirst().getOwner();
        User secondCallSeller = repository.findOpenSellOrders(10L, 1L, 1).getFirst().getOwner();

        assertNotSame(firstCallSeller, secondCallSeller);
        verify(dao, times(2)).findOpenSellOrders(
                10L, OrderStatus.OPEN, 1L, PageRequest.of(0, 1));
        verifyNoMoreInteractions(dao);
    }

    @Test
    void cachedMappingSharesSellerByIdAcrossDtos() {
        PlayerJPADTO player = new PlayerJPADTO(10L, "Player", 20.0, List.of());
        UserJPADTO seller = UserJPADTO.desdeModelo(new User(2L, "seller", "seller@test.com", "pass", 10.0, List.of(), new UserDailyBonus()));
        UserJPADTO sameSellerOtherDto = UserJPADTO.desdeModelo(new User(2L, "seller", "seller@test.com", "pass", 10.0, List.of(), new UserDailyBonus()));
        UserJPADTO otherSeller = UserJPADTO.desdeModelo(new User(3L, "other", "other@test.com", "pass", 10.0, List.of(), new UserDailyBonus()));
        Map<Long, User> sellersCache = new HashMap<>();

        var first = new OrdenDeVentaJPADTO(1L, seller, player, new TokenJPADTO(101L, null, player),
                20.0, OrderStatus.OPEN, Instant.now()).aModelo(sellersCache);
        var second = new OrdenDeVentaJPADTO(2L, sameSellerOtherDto, player, new TokenJPADTO(102L, null, player),
                20.0, OrderStatus.OPEN, Instant.now()).aModelo(sellersCache);
        var third = new OrdenDeVentaJPADTO(3L, otherSeller, player, new TokenJPADTO(103L, null, player),
                20.0, OrderStatus.OPEN, Instant.now()).aModelo(sellersCache);

        assertSame(first.getOwner(), second.getOwner());
        assertNotSame(first.getOwner(), third.getOwner());
        assertEquals(Set.of(2L, 3L), sellersCache.keySet());
        assertSame(sellersCache.get(2L), first.getOwner());
        assertTrue(first.getPlayer().getTokens().isEmpty());
        assertSame(first.getPlayer(), first.getToken().getPlayer());
    }

    @Test
    void cachedMappingDoesNotConvertOwnerWhenSellerIsCached() {
        User cachedSeller = new User(2L);
        UserJPADTO owner = mock(UserJPADTO.class);
        when(owner.getId()).thenReturn(2L);
        PlayerJPADTO player = new PlayerJPADTO(10L, "Player", 20.0, List.of());
        Map<Long, User> sellersCache = new HashMap<>(Map.of(2L, cachedSeller));

        var order = new OrdenDeVentaJPADTO(1L, owner, player, new TokenJPADTO(101L, null, player),
                20.0, OrderStatus.OPEN, Instant.now()).aModelo(sellersCache);

        assertSame(cachedSeller, order.getOwner());
        verify(owner).getId();
        verifyNoMoreInteractions(owner);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void repositoryDoesNotQueryForNonPositiveQuantity(int quantity) {
        SellOrderDAOJPA dao = mock(SellOrderDAOJPA.class);

        assertTrue(new OrdenDeCompraRepositoryImpl(dao).findOpenSellOrders(10L, 1L, quantity).isEmpty());

        verifyNoInteractions(dao);
    }

    @Test
    void conflictCheckUsesOneQueryForAllSelectedTokens() {
        SellOrderDAOJPA dao = mock(SellOrderDAOJPA.class);
        when(dao.findFirstTokenIdWithStatus(List.of(101L, 102L), OrderStatus.OPEN)).thenReturn(102L);
        assertEquals(Optional.of(102L), new OrdenDeCompraRepositoryImpl(dao)
                .findFirstTokenIdWithOpenOrder(List.of(101L, 102L)));
        verify(dao).findFirstTokenIdWithStatus(List.of(101L, 102L), OrderStatus.OPEN);
        verifyNoMoreInteractions(dao);
    }

    @Test
    void emptyConflictCheckDoesNotQueryDatabase() {
        SellOrderDAOJPA dao = mock(SellOrderDAOJPA.class);
        assertTrue(new OrdenDeCompraRepositoryImpl(dao).findFirstTokenIdWithOpenOrder(List.of()).isEmpty());
        verifyNoInteractions(dao);
    }
}
