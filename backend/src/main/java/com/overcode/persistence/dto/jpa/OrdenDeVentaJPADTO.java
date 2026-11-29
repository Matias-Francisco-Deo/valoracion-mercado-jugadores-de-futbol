package com.overcode.persistence.dto.jpa;

import com.overcode.model.market.orden.OrdenDeVenta;
import com.overcode.model.market.orden.OrderStatus;
import com.overcode.model.player.Player;
import com.overcode.model.token.Token;
import com.overcode.model.user.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Map;

@Entity
@Table(name = "sell_orders", indexes = {
    @Index(name = "idx_sellorder_match", columnList = "player_id, status, price, created_at")
})
@Getter
@Setter
@NoArgsConstructor
public class OrdenDeVentaJPADTO {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserJPADTO owner;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "player_id", nullable = false)
    private PlayerJPADTO player;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "token_id", nullable = false)
    private TokenJPADTO token;

    @Column(name = "price", nullable = false)
    private Double price;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    private OrderStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public OrdenDeVentaJPADTO(Long id, UserJPADTO owner, PlayerJPADTO player, TokenJPADTO token, Double price, OrderStatus status, Instant createdAt) {
        this.id = id;
        this.owner = owner;
        this.player = player;
        this.token = token;
        this.price = price;
        this.status = status;
        this.createdAt = createdAt;
    }

    public OrdenDeVenta aModelo() {
        return new OrdenDeVenta(id, owner.aModelo(), player.aModelo(), token.aModelo(), price, status, createdAt);
    }

    public OrdenDeVenta aModelo(User seller) {
        Player jugador = aModeloJugadorLiviano();
        Token tokenVendido = new Token(token.getId(), null, jugador);
        return new OrdenDeVenta(id, seller, jugador, tokenVendido, price, status, createdAt);
    }

    public OrdenDeVenta aModelo(Map<Long, User> sellersCache) {
        User seller = sellersCache.computeIfAbsent(
                owner.getId(),
                sellerId -> owner.aModeloSinTokens()
        );
        return aModelo(seller);
    }

    //solo los datos que usan la compra y el guardado posterior, sin tokens, equipo ni estadisticas
    private Player aModeloJugadorLiviano() {
        Player jugador = new Player(player.getId());
        jugador.setExternalId(player.getExternalId());
        jugador.setName(player.getName());
        jugador.setCurrentPrice(player.getCurrentPrice());
        jugador.setTokens(new ArrayList<>());
        return jugador;
    }

    public static OrdenDeVentaJPADTO desdeModelo(OrdenDeVenta modelo) {
        if (modelo == null) {
            return null;
        }
        OrdenDeVentaJPADTO dto = new OrdenDeVentaJPADTO();
        dto.setId(modelo.getId());
        dto.setOwner(UserJPADTO.desdeModelo(modelo.getOwner()));
        dto.setPlayer(PlayerJPADTO.desdeModelo(modelo.getPlayer()));
        dto.setToken(TokenJPADTO.desdeModelo(modelo.getToken()));
        dto.setPrice(modelo.getPrice());
        dto.setStatus(modelo.getStatus());
        dto.setCreatedAt(modelo.getCreatedAt());
        return dto;
    }
}
