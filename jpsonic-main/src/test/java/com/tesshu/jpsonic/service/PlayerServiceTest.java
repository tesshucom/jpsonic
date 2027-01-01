/*
 * This file is part of Jpsonic.
 *
 * Jpsonic is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Jpsonic is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 *
 * (C) 2021 tesshucom
 */

package com.tesshu.jpsonic.service;

import static com.tesshu.jpsonic.infrastructure.db.DatabaseTimeTestUtils.now;
import static com.tesshu.jpsonic.service.ServiceMockUtils.mock;
import static org.junit.Assert.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.annotation.Documented;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;

import com.tesshu.jpsonic.domain.model.TranscodingDefinition.BitRateLimit;
import com.tesshu.jpsonic.domain.provider.resource.MusicFolderProvider;
import com.tesshu.jpsonic.domain.registrar.MusicFolderRegistrar;
import com.tesshu.jpsonic.feature.auth.jwt.JWTAuthenticationToken;
import com.tesshu.jpsonic.infrastructure.db.DatabaseTimeTestUtils;
import com.tesshu.jpsonic.persistence.api.entity.Player;
import com.tesshu.jpsonic.persistence.api.entity.Transcoding;
import com.tesshu.jpsonic.persistence.api.repository.PlayerDao;
import com.tesshu.jpsonic.persistence.api.repository.TranscodingDao;
import com.tesshu.jpsonic.persistence.core.entity.User;
import com.tesshu.jpsonic.persistence.core.entity.UserSettings;
import com.tesshu.jpsonic.persistence.core.repository.UserDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.mock.web.MockHttpServletRequest;

@SuppressWarnings("PMD.TooManyStaticImports")
class PlayerServiceTest {

    private PlayerDao playerDao;
    private UserDao userDao;
    private TranscodingDao transcodingDao;
    private TranscodingService transcodingService;
    private PlayerService playerService;

    @BeforeEach
    void setup() throws ExecutionException {
        playerDao = mock(PlayerDao.class);
        userDao = mock(UserDao.class);
        transcodingDao = mock(TranscodingDao.class);
        transcodingService = mock(TranscodingService.class);
        List<Transcoding> transcodings = new ArrayList<>(transcodingDao.getAllTranscodings());
        Transcoding inactiveTranscoding = new Transcoding(10, "aac",
                "mp3 ogg oga m4a flac wav wma aif aiff ape mpc shn", "aac",
                "ffmpeg -i %s -map 0:0 -b:a %bk -v 0 -f mp3 -", null, null, false);
        transcodings.add(inactiveTranscoding);
        when(transcodingService.getAllTranscodings()).thenReturn(transcodings);
        MusicFolderProvider musicFolderProvider = mock(MusicFolderProvider.class);
        MusicFolderRegistrar musicFolderRegistrar = mock(MusicFolderRegistrar.class);
        playerService = new PlayerService(playerDao, null,
                new UserService(userDao, musicFolderProvider, musicFolderRegistrar,
                        DatabaseTimeTestUtils.createDatabaseTime()),
                transcodingService, DatabaseTimeTestUtils.createDatabaseTime());
    }

    @Test
    void testInit() {
        playerService.init();
        verify(playerDao, times(1)).deleteOldPlayers(anyInt());
    }

    @Documented
    private @interface GetGuestPlayerLastSeenDecision {
        @interface Conditions {
            @interface IsExists {
                @interface False {
                }

                @interface True {
                    @interface LastSeen {
                        @interface Today {
                        }

                        @interface Old {
                        }
                    }
                }
            }

            @interface Request {
                @interface Null {
                }

                @interface WithIp {
                }
            }
        }

        @interface Results {
            @interface LastSeen {
                @interface Today {
                }
            }
        }
    }

    /**
     * @see PlayerDao#deleteOldPlayers(int)
     */
    @SuppressWarnings("PMD.AvoidUsingHardCodedIP") // It's test code!
    @Nested
    class GetGuestPlayerTest {

        private static final String PLAYER_IP = "192.168.1.2";

        @GetGuestPlayerLastSeenDecision.Conditions.IsExists.False
        @GetGuestPlayerLastSeenDecision.Conditions.Request.Null
        @GetGuestPlayerLastSeenDecision.Results.LastSeen.Today
        @Test
        void c01() {
            LocalDate today = Instant.now().atZone(ZoneId.systemDefault()).toLocalDate();

            Mockito.clearInvocations(playerDao);

            Player player = playerService.getGuestPlayer(null);
            assertNotNull(player.getLastSeen());

            LocalDate lastSeenDate = player
                .getLastSeen()
                .atZone(ZoneId.systemDefault())
                .toLocalDate();

            assertEquals(today, lastSeenDate);

            verify(playerDao, Mockito.never()).updatePlayer(Mockito.any(Player.class));
            verify(playerDao, times(1)).createPlayer(Mockito.any(Player.class));
            verify(transcodingService, Mockito.never())
                .setTranscodingsForPlayer(Mockito.any(Player.class), Mockito.anyList());
        }

        @GetGuestPlayerLastSeenDecision.Conditions.IsExists.True.LastSeen.Today
        @GetGuestPlayerLastSeenDecision.Conditions.Request.Null
        @GetGuestPlayerLastSeenDecision.Results.LastSeen.Today
        @Test
        void c02() {
            Instant todayInstant = Instant.now();

            Player dummy = playerService.getGuestPlayer(null);
            Player playerWithIp = new Player();
            playerWithIp.setIpAddress(PLAYER_IP);
            playerWithIp.setLastSeen(todayInstant);

            when(playerDao
                .getPlayersForUserAndClientId(Mockito.nullable(String.class),
                        Mockito.nullable(String.class)))
                .thenReturn(List.of(playerWithIp, dummy));

            Mockito.clearInvocations(playerDao);

            Player player = playerService.getGuestPlayer(null);
            assertNotNull(player.getLastSeen());

            LocalDate lastSeenDate = player
                .getLastSeen()
                .atZone(ZoneId.systemDefault())
                .toLocalDate();
            LocalDate todayDate = todayInstant.atZone(ZoneId.systemDefault()).toLocalDate();

            assertEquals(todayDate, lastSeenDate);

            verify(playerDao, Mockito.never()).updatePlayer(Mockito.any(Player.class));
            verify(playerDao, Mockito.never()).createPlayer(Mockito.any(Player.class));
            verify(transcodingService, Mockito.never())
                .setTranscodingsForPlayer(Mockito.any(Player.class), Mockito.anyList());
        }

        @GetGuestPlayerLastSeenDecision.Conditions.IsExists.True.LastSeen.Old
        @GetGuestPlayerLastSeenDecision.Conditions.Request.Null
        @GetGuestPlayerLastSeenDecision.Results.LastSeen.Today
        @Test
        void c03() {
            Player dummy = playerService.getGuestPlayer(null);
            Instant old = dummy.getLastSeen().minus(2, ChronoUnit.DAYS);
            dummy.setLastSeen(old);

            when(playerDao
                .getPlayersForUserAndClientId(Mockito.nullable(String.class),
                        Mockito.nullable(String.class)))
                .thenReturn(List.of(dummy));

            Mockito.clearInvocations(playerDao);
            Player player = playerService.getGuestPlayer(null);

            assertNotNull(player.getLastSeen());

            LocalDate lastSeen = player.getLastSeen().atZone(ZoneId.systemDefault()).toLocalDate();
            LocalDate today = Instant.now().atZone(ZoneId.systemDefault()).toLocalDate();

            assertEquals(today, lastSeen);

            verify(playerDao, times(1)).updatePlayer(Mockito.any(Player.class));
            verify(playerDao, Mockito.never()).createPlayer(Mockito.any(Player.class));
            verify(transcodingService, Mockito.never())
                .setTranscodingsForPlayer(Mockito.any(Player.class), Mockito.anyList());
        }

        @GetGuestPlayerLastSeenDecision.Conditions.IsExists.False
        @GetGuestPlayerLastSeenDecision.Conditions.Request.WithIp
        @GetGuestPlayerLastSeenDecision.Results.LastSeen.Today
        @Test
        void c04() {

            when(playerDao
                .getPlayersForUserAndClientId(Mockito.nullable(String.class),
                        Mockito.nullable(String.class)))
                .thenReturn(Collections.emptyList());

            MockHttpServletRequest req = new MockHttpServletRequest();
            req.setRemoteAddr(PLAYER_IP);

            Mockito.clearInvocations(playerDao);
            Player player = playerService.getGuestPlayer(req);

            assertEquals(PLAYER_IP, player.getIpAddress());
            assertNotNull(player.getLastSeen());

            LocalDate lastSeenDate = LocalDate
                .ofInstant(player.getLastSeen(), ZoneId.systemDefault());
            LocalDate today = LocalDate.now(ZoneId.systemDefault());
            assertEquals(today, lastSeenDate);

            verify(playerDao, Mockito.never()).updatePlayer(Mockito.any(Player.class));
            verify(playerDao, times(1)).createPlayer(Mockito.any(Player.class));
            verify(transcodingService, Mockito.never())
                .setTranscodingsForPlayer(Mockito.any(Player.class), Mockito.anyList());
        }

        @GetGuestPlayerLastSeenDecision.Conditions.IsExists.True
        @GetGuestPlayerLastSeenDecision.Conditions.Request.WithIp
        @GetGuestPlayerLastSeenDecision.Results.LastSeen.Today
        @Test
        void c05() {
            Player dummy = playerService.getGuestPlayer(null);
            Player playerWithIp = new Player();
            playerWithIp.setIpAddress(PLAYER_IP);
            playerWithIp.setLastSeen(Instant.now());

            when(playerDao
                .getPlayersForUserAndClientId(Mockito.nullable(String.class),
                        Mockito.nullable(String.class)))
                .thenReturn(Arrays.asList(dummy, playerWithIp));

            MockHttpServletRequest req = new MockHttpServletRequest();
            req.setRemoteAddr(PLAYER_IP);

            Mockito.clearInvocations(playerDao);
            Player player = playerService.getGuestPlayer(req);

            assertEquals(PLAYER_IP, player.getIpAddress());
            assertNotNull(player.getLastSeen());

            LocalDate today = LocalDate.now(ZoneId.systemDefault());
            LocalDate lastSeenDate = LocalDate
                .ofInstant(player.getLastSeen(), ZoneId.systemDefault());

            assertEquals(today, lastSeenDate);

            verify(playerDao, Mockito.never()).updatePlayer(Mockito.any(Player.class));
            verify(playerDao, Mockito.never()).createPlayer(Mockito.any(Player.class));
            verify(transcodingService, Mockito.never())
                .setTranscodingsForPlayer(Mockito.any(Player.class), Mockito.anyList());
        }

    }

    @Nested
    class CreatePlayerTest {

        @Test
        void testCreatePlayer() {
            Player player = new Player();

            ArgumentCaptor<Player> playerCaptor = ArgumentCaptor.forClass(Player.class);
            Mockito.doNothing().when(playerDao).createPlayer(playerCaptor.capture());
            @SuppressWarnings("unchecked")
            ArgumentCaptor<List<Transcoding>> transcodingsCaptor = ArgumentCaptor
                .forClass(List.class);
            Mockito
                .doNothing()
                .when(transcodingService)
                .setTranscodingsForPlayer(Mockito.any(Player.class), transcodingsCaptor.capture());

            playerService.createPlayer(player);

            Player createdPlayer = playerCaptor.getValue();
            assertNull(createdPlayer.getUsername());
            assertEquals(BitRateLimit.OFF, createdPlayer.getBitRateLimit());
            assertEquals(transcodingDao.getAllTranscodings(), transcodingsCaptor.getValue());
        }

        @SuppressWarnings("unchecked")
        @Test
        void testGuestPlayer() {
            ArgumentCaptor<Player> playerCaptor = ArgumentCaptor.forClass(Player.class);
            Mockito.doNothing().when(playerDao).createPlayer(playerCaptor.capture());
            ArgumentCaptor<List<Transcoding>> transcodingsCaptor = ArgumentCaptor
                .forClass(List.class);
            Mockito
                .doNothing()
                .when(transcodingService)
                .setTranscodingsForPlayer(Mockito.any(Player.class), transcodingsCaptor.capture());

            playerService.getGuestPlayer(null);

            Player createdPlayer = playerCaptor.getValue();
            assertEquals(User.USERNAME_GUEST, createdPlayer.getUsername());
            assertEquals(BitRateLimit.OFF, createdPlayer.getBitRateLimit());
            verify(transcodingService, Mockito.never())
                .setTranscodingsForPlayer(Mockito.any(Player.class), Mockito.any(List.class));
        }

        @SuppressWarnings("unchecked")
        @Test
        void testAnonymousPlayer() {
            Player player = new Player();
            player.setUsername(JWTAuthenticationToken.USERNAME_ANONYMOUS);

            ArgumentCaptor<Player> playerCaptor = ArgumentCaptor.forClass(Player.class);
            Mockito.doNothing().when(playerDao).createPlayer(playerCaptor.capture());
            ArgumentCaptor<List<Transcoding>> transcodingsCaptor = ArgumentCaptor
                .forClass(List.class);
            Mockito
                .doNothing()
                .when(transcodingService)
                .setTranscodingsForPlayer(Mockito.any(Player.class), transcodingsCaptor.capture());

            playerService.createPlayer(player);

            Player createdPlayer = playerCaptor.getValue();
            assertEquals(JWTAuthenticationToken.USERNAME_ANONYMOUS, createdPlayer.getUsername());
            assertEquals(BitRateLimit.OFF, createdPlayer.getBitRateLimit());
            assertEquals(transcodingDao.getAllTranscodings(), transcodingsCaptor.getValue());
        }

        @Test
        void testCreatePlayerForExistingUser() {
            Player player = new Player();
            player.setId(0);
            player.setUsername("existingUser");

            UserSettings settings = new UserSettings();
            settings.setBitRateLimit(BitRateLimit.MAX_128);
            when(userDao.getUserSettings(player.getUsername())).thenReturn(settings);

            ArgumentCaptor<Player> playerCaptor = ArgumentCaptor.forClass(Player.class);
            Mockito.doNothing().when(playerDao).createPlayer(playerCaptor.capture());
            @SuppressWarnings("unchecked")
            ArgumentCaptor<List<Transcoding>> transcodingsCaptor = ArgumentCaptor
                .forClass(List.class);
            Mockito
                .doNothing()
                .when(transcodingService)
                .setTranscodingsForPlayer(Mockito.any(Player.class), transcodingsCaptor.capture());

            playerService.createPlayer(player);

            Player createdPlayer = playerCaptor.getValue();
            assertEquals(player.getUsername(), createdPlayer.getUsername());
            assertEquals(BitRateLimit.MAX_128, createdPlayer.getBitRateLimit());
            assertEquals(transcodingDao.getAllTranscodings(), transcodingsCaptor.getValue());
        }
    }

    @Test
    void testIsToBeUpdate() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        Player player = new Player();
        assertNull(player.getLastSeen());
        assertTrue(playerService.isToBeUpdate(req, true, player));
        assertNotNull(player.getLastSeen());
    }

    @Nested
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class GetUPnPPlayerTest {

        @Test
        void testGetAndCreate() {
            Player player = playerService.getUPnPPlayer();
            assertEquals("Jpsonic UPnP Player", player.getClientId());

            when(playerDao.getPlayersForUserAndClientId(player.getUsername(), player.getClientId()))
                .thenReturn(List.of(player));
            player = playerService.getUPnPPlayer();
            assertEquals("Jpsonic UPnP Player", player.getClientId());
        }

        @Test
        @Order(2)
        void testLastseen() {
            Player player = playerService.getUPnPPlayer();
            Instant lastSeen = player.getLastSeen();
            assertNotNull(lastSeen);

            Instant daysAgo = player.getLastSeen().minus(100, ChronoUnit.DAYS);
            player.setLastSeen(daysAgo);
            when(playerDao.getPlayersForUserAndClientId(player.getUsername(), player.getClientId()))
                .thenReturn(List.of(player));
            player = playerService.getUPnPPlayer();
            assertFalse(player.getLastSeen().plus(1, ChronoUnit.DAYS).isBefore(now()));
        }
    }
}
