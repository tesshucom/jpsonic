/*
 * This file is part of Jpsonic.
 *
 * Jpsonic is free software: you can redistribute it and/or modify it under the terms of the GNU
 * General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * Jpsonic is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even
 * the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General
 * Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along with this program. If
 * not, see <http://www.gnu.org/licenses/>.
 *
 * (C) 2021 tesshucom
 */

package com.tesshu.jpsonic.controller;

import static com.tesshu.jpsonic.service.ServiceMockUtils.mock;
import static org.junit.Assert.assertNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutionException;

import com.tesshu.jpsonic.controller.form.UserSettingsCommand;
import com.tesshu.jpsonic.domain.model.TranscodingDefinition.BitRateLimit;
import com.tesshu.jpsonic.domain.provider.resource.MusicFolderProvider;
import com.tesshu.jpsonic.domain.registrar.MusicFolderRegistrar;
import com.tesshu.jpsonic.infrastructure.db.DatabaseTimeTestUtils;
import com.tesshu.jpsonic.infrastructure.settings.SettingsFacade;
import com.tesshu.jpsonic.infrastructure.settings.SettingsFacadeBuilder;
import com.tesshu.jpsonic.persistence.api.entity.Player;
import com.tesshu.jpsonic.persistence.core.entity.User;
import com.tesshu.jpsonic.persistence.core.entity.UserSettings;
import com.tesshu.jpsonic.service.PlayerService;
import com.tesshu.jpsonic.service.ServiceMockUtils;
import com.tesshu.jpsonic.service.ShareService;
import com.tesshu.jpsonic.service.TranscodingService;
import com.tesshu.jpsonic.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.ModelAndView;

@SuppressWarnings("PMD.TooManyStaticImports")
class UserSettingsControllerTest {

    private UserService userService;
    private MusicFolderRegistrar musicFolderRegistrar;
    private PlayerService playerService;
    private UserSettingsController controller;
    private MockMvc mockMvc;

    @BeforeEach
    void setup() throws ExecutionException {
        userService = mock(UserService.class);
        MusicFolderProvider musicFolderProvider = mock(MusicFolderProvider.class);
        musicFolderRegistrar = mock(MusicFolderRegistrar.class);
        playerService = mock(PlayerService.class);
        SettingsFacade settingsFacade = SettingsFacadeBuilder.create().build();
        controller = new UserSettingsController(settingsFacade, musicFolderProvider,
                musicFolderRegistrar, userService, mock(TranscodingService.class),
                mock(ShareService.class), playerService,
                DatabaseTimeTestUtils.createDatabaseTime());
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @WithMockUser(username = ServiceMockUtils.ADMIN_NAME)
    @Test
    void testGet() throws Exception {
        // User creation
        MvcResult result = mockMvc
            .perform(MockMvcRequestBuilders.get("/" + ViewName.USER_SETTINGS.value()))
            .andExpect(MockMvcResultMatchers.status().isOk())
            .andReturn();
        assertNotNull(result);
        ModelAndView modelAndView = result.getModelAndView();
        assertEquals("userSettings", modelAndView.getViewName());
        UserSettingsCommand command = (UserSettingsCommand) modelAndView
            .getModelMap()
            .get(Attributes.Model.Command.VALUE);
        assertNotNull(command);
        assertTrue(command.isNewUser());
        assertNull(command.getUsername());

        // User update
        User user0 = new User("user0", null, null);
        User user1 = new User("user1", null, null);
        User user2 = new User("user2", null, null);
        List<User> users = Arrays.asList(user0, user1, user2);
        Mockito.when(userService.getAllUsers()).thenReturn(users);
        Mockito
            .when(userService.getUserSettings(anyString()))
            .thenReturn(new UserSettings(user2.getUsername()));
        result = mockMvc
            .perform(MockMvcRequestBuilders
                .get("/" + ViewName.USER_SETTINGS.value())
                .param(Attributes.Redirect.USER_INDEX.value(), "2"))
            .andExpect(MockMvcResultMatchers.status().isOk())
            .andReturn();
        assertNotNull(result);
        modelAndView = result.getModelAndView();
        assertEquals("userSettings", modelAndView.getViewName());
        command = (UserSettingsCommand) modelAndView
            .getModelMap()
            .get(Attributes.Model.Command.VALUE);
        assertNotNull(command);
        assertFalse(command.isNewUser());
        assertEquals(user2.getUsername(), command.getUsername());
    }

    @WithMockUser(username = ServiceMockUtils.ADMIN_NAME)
    @Test
    void testPost() throws Exception {
        MvcResult result = mockMvc
            .perform(MockMvcRequestBuilders.get("/" + ViewName.USER_SETTINGS.value()))
            .andExpect(MockMvcResultMatchers.status().isOk())
            .andReturn();
        assertNotNull(result);
        ModelAndView modelAndView = result.getModelAndView();
        assertEquals("userSettings", modelAndView.getViewName());

        UserSettingsCommand command = (UserSettingsCommand) modelAndView
            .getModelMap()
            .get(Attributes.Model.Command.VALUE);
        assertNotNull(command);

        result = mockMvc
            .perform(MockMvcRequestBuilders
                .post("/" + ViewName.USER_SETTINGS.value())
                .flashAttr(Attributes.Model.Command.VALUE, command))
            .andExpect(MockMvcResultMatchers.status().isFound())
            .andExpect(MockMvcResultMatchers.redirectedUrl(ViewName.USER_SETTINGS.value()))
            .andExpect(MockMvcResultMatchers.status().is3xxRedirection())
            .andReturn();
        assertNotNull(result);
    }

    @Nested
    class UpdateUserTest {

        @Test
        void testUpdateUser() throws Exception {

            User user = new User("updateTest", "notChangedPassword", "");
            Mockito.when(userService.getUserByNameStrict(user.getUsername())).thenReturn(user);
            UserSettings settings = new UserSettings(user.getUsername());
            Mockito.when(userService.getUserSettings(user.getUsername())).thenReturn(settings);

            UserSettingsCommand command = new UserSettingsCommand();
            command.setUsername(user.getUsername());
            command.setLdapAuthenticated(true);
            command.setPasswordChange(false);
            command.setPassword("updatedPassword");
            command.setEmail("updatedEmail");
            command.setAdminRole(true);
            command.setSettingsRole(true);
            command.setStreamRole(true);
            command.setDownloadRole(true);
            command.setUploadRole(true);
            command.setShareRole(true);
            command.setCoverArtRole(true);
            command.setCommentRole(true);
            command.setPodcastRole(true);
            command.setBitRateLimit(BitRateLimit.OFF);
            command.setAllowedMusicFolderIds(1, 2, 3);

            ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
            Mockito.doNothing().when(userService).updateUser(userCaptor.capture());
            ArgumentCaptor<UserSettings> settingsCaptor = ArgumentCaptor
                .forClass(UserSettings.class);
            Mockito.doNothing().when(userService).updateUserSettings(settingsCaptor.capture());
            @SuppressWarnings("unchecked")
            ArgumentCaptor<List<Integer>> idsCaptor = ArgumentCaptor.forClass(List.class);
            Mockito
                .doNothing()
                .when(musicFolderRegistrar)
                .setMusicFoldersForUser(anyString(), idsCaptor.capture());

            controller.updateUser(command);

            User updatedUser = userCaptor.getValue();
            assertEquals("updateTest", updatedUser.getUsername());
            assertEquals("notChangedPassword", updatedUser.getPassword());
            assertEquals("updatedEmail", updatedUser.getEmail());
            assertTrue(updatedUser.isAdminRole());
            assertTrue(updatedUser.isSettingsRole());
            assertTrue(updatedUser.isStreamRole());
            assertTrue(updatedUser.isDownloadRole());
            assertTrue(updatedUser.isUploadRole());
            assertTrue(updatedUser.isShareRole());
            assertTrue(updatedUser.isCoverArtRole());
            assertTrue(updatedUser.isCommentRole());
            assertTrue(updatedUser.isPodcastRole());
            UserSettings updatedSettings = settingsCaptor.getValue();
            assertEquals(BitRateLimit.OFF, updatedSettings.getBitRateLimit());
            assertNotNull(updatedSettings.getChanged());
            assertEquals(Arrays.asList(1, 2, 3), idsCaptor.getValue());
        }

        @Test
        void testUpdateUserChangePass() throws Exception {

            User user = new User("changePass", "", "");
            Mockito.when(userService.getUserByNameStrict(user.getUsername())).thenReturn(user);
            UserSettings settings = new UserSettings(user.getUsername());
            Mockito.when(userService.getUserSettings(user.getUsername())).thenReturn(settings);

            UserSettingsCommand command = new UserSettingsCommand();
            command.setUsername(user.getUsername());

            command.setPasswordChange(true);
            command.setPassword("updatedPassword");

            ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
            Mockito.doNothing().when(userService).updateUser(userCaptor.capture());

            controller.updateUser(command);

            User updatedUser = userCaptor.getValue();
            assertEquals("updatedPassword", updatedUser.getPassword());
        }

        /*
         * When the bit rate is changed, the value of the player whose value is set to
         * be larger than that value is changed to the new value.
         */
        @Test
        void testUpdateUserChangeBitRateLimit() throws Exception {

            User user = new User("changeTranscode", "", "");
            Mockito.when(userService.getUserByNameStrict(user.getUsername())).thenReturn(user);
            UserSettings settings = new UserSettings(user.getUsername());
            Mockito.when(userService.getUserSettings(user.getUsername())).thenReturn(settings);

            final List<Player> players = new ArrayList<>();
            Player player1 = new Player();
            player1.setId(1);
            player1.setUsername(user.getUsername());
            player1.setBitRateLimit(BitRateLimit.OFF);
            players.add(player1);
            Player player2 = new Player();
            player2.setId(2);
            player2.setUsername(user.getUsername());
            player2.setBitRateLimit(BitRateLimit.MAX_128);
            players.add(player2);
            Player player3 = new Player();
            player3.setId(3);
            player3.setUsername(user.getUsername());
            player3.setBitRateLimit(BitRateLimit.MAX_256);
            players.add(player3);
            Player player4 = new Player();
            player4.setId(4);
            player4.setUsername(user.getUsername());
            player4.setBitRateLimit(BitRateLimit.MAX_320);
            players.add(player4);
            Mockito.when(playerService.getAllPlayers()).thenReturn(players);

            // When changed to 256...
            UserSettingsCommand command = new UserSettingsCommand();
            command.setUsername(user.getUsername());
            command.setBitRateLimit(BitRateLimit.MAX_256);

            ArgumentCaptor<Player> playerCaptor = ArgumentCaptor.forClass(Player.class);
            Mockito.doNothing().when(playerService).updatePlayer(playerCaptor.capture());

            controller.updateUser(command);

            List<Player> updatedPlayers = playerCaptor.getAllValues();
            assertEquals(2, updatedPlayers.size());

            // OFF and 320 will be changed to 256
            assertEquals(1, updatedPlayers.get(0).getId());
            assertEquals(BitRateLimit.MAX_256, updatedPlayers.get(0).getBitRateLimit());
            assertEquals(4, updatedPlayers.get(1).getId());
            assertEquals(BitRateLimit.MAX_256, updatedPlayers.get(1).getBitRateLimit());
        }
    }
}
