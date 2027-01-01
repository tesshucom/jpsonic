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

package com.tesshu.jpsonic.controller;

import static com.tesshu.jpsonic.infrastructure.db.DatabaseTimeTestUtils.now;
import static com.tesshu.jpsonic.service.ServiceMockUtils.mock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.annotation.Documented;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import com.tesshu.jpsonic.MusicFolderTestDataUtils;
import com.tesshu.jpsonic.controller.form.MusicFolderSettingsCommand;
import com.tesshu.jpsonic.controller.form.MusicFolderSettingsCommand.MusicFolderInfo;
import com.tesshu.jpsonic.domain.model.MusicFolder;
import com.tesshu.jpsonic.domain.provider.resource.MusicFolderProvider;
import com.tesshu.jpsonic.domain.provider.state.ScannerManager;
import com.tesshu.jpsonic.domain.registrar.MusicFolderRegistrar;
import com.tesshu.jpsonic.infrastructure.db.DatabaseTimeTestUtils;
import com.tesshu.jpsonic.infrastructure.filesystem.RootPathEntryGuard;
import com.tesshu.jpsonic.infrastructure.settings.SKeys;
import com.tesshu.jpsonic.infrastructure.settings.SettingsFacade;
import com.tesshu.jpsonic.infrastructure.settings.SettingsFacadeBuilder;
import com.tesshu.jpsonic.service.ServiceMockUtils;
import com.tesshu.jpsonic.service.ShareService;
import com.tesshu.jpsonic.service.UserService;
import org.apache.commons.lang3.StringUtils;
import org.junit.Ignore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@SuppressWarnings({ "PMD.TooManyStaticImports", "PMD.AvoidDuplicateLiterals" })
class MusicFolderSettingsControllerTest {

    private static final String VIEW_NAME = "musicFolderSettings";

    private SettingsFacade settingsFacade;
    private MusicFolderProvider musicFolderProvider;
    private MusicFolderRegistrar musicFolderRegistrar;
    private ScannerManager scannerManager;
    private MusicFolderSettingsController controller;
    private MockMvc mockMvc;

    @BeforeEach
    void setup() {
        settingsFacade = SettingsFacadeBuilder.create().build();
        init();
    }

    @Ignore
    void init() {
        musicFolderProvider = mock(MusicFolderProvider.class);
        musicFolderRegistrar = mock(MusicFolderRegistrar.class);
        scannerManager = mock(ScannerManager.class);
        controller = new MusicFolderSettingsController(settingsFacade, musicFolderProvider,
                musicFolderRegistrar, mock(UserService.class), scannerManager,
                mock(ShareService.class), mock(OutlineHelpSelector.class),
                DatabaseTimeTestUtils.createDatabaseTime(), mock(ApplicationEventPublisher.class));
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Order(1)
    @WithMockUser(username = ServiceMockUtils.ADMIN_NAME)
    @Test
    void testGet() throws Exception {
        MvcResult result = mockMvc
            .perform(MockMvcRequestBuilders.get("/" + ViewName.MUSIC_FOLDER_SETTINGS.value()))
            .andExpect(MockMvcResultMatchers.status().isOk())
            .andReturn();
        assertNotNull(result);
        ModelAndView modelAndView = result.getModelAndView();
        assertEquals(VIEW_NAME, modelAndView.getViewName());

        MusicFolderSettingsCommand command = (MusicFolderSettingsCommand) modelAndView
            .getModelMap()
            .get(Attributes.Model.Command.VALUE);
        assertNotNull(command);
    }

    @Order(2)
    @WithMockUser(username = ServiceMockUtils.ADMIN_NAME)
    @Test
    void testDoScan() throws Exception {

        doNothing().when(scannerManager).scanLibrary();

        MvcResult result = mockMvc
            .perform(MockMvcRequestBuilders
                .get("/" + ViewName.MUSIC_FOLDER_SETTINGS.value())
                .param(Attributes.Request.NameConstants.SCAN_NOW, "true"))
            .andExpect(MockMvcResultMatchers.status().isOk())
            .andReturn();
        assertNotNull(result);
        ModelAndView modelAndView = result.getModelAndView();
        assertEquals(VIEW_NAME, modelAndView.getViewName());

        MusicFolderSettingsCommand command = (MusicFolderSettingsCommand) modelAndView
            .getModelMap()
            .get(Attributes.Model.Command.VALUE);
        assertNotNull(command);

        verify(scannerManager, times(1)).scanLibrary();
    }

    @Order(4)
    @WithMockUser(username = ServiceMockUtils.ADMIN_NAME)
    @Test
    void testPost() throws Exception {
        MvcResult result = mockMvc
            .perform(MockMvcRequestBuilders.get("/" + ViewName.MUSIC_FOLDER_SETTINGS.value()))
            .andExpect(MockMvcResultMatchers.status().isOk())
            .andReturn();
        assertNotNull(result);
        ModelAndView modelAndView = result.getModelAndView();
        assertEquals(VIEW_NAME, modelAndView.getViewName());

        MusicFolderSettingsCommand command = (MusicFolderSettingsCommand) modelAndView
            .getModelMap()
            .get(Attributes.Model.Command.VALUE);
        assertNotNull(command);

        result = mockMvc
            .perform(MockMvcRequestBuilders
                .post("/" + ViewName.MUSIC_FOLDER_SETTINGS.value())
                .flashAttr(Attributes.Model.Command.VALUE, command))
            .andExpect(MockMvcResultMatchers.status().isFound())
            .andExpect(MockMvcResultMatchers.redirectedUrl(ViewName.MUSIC_FOLDER_SETTINGS.value()))
            .andExpect(MockMvcResultMatchers.status().is3xxRedirection())
            .andReturn();
        assertNotNull(result);
    }

    @interface CreateMusicFolderDecision {
        @interface NewMusicFolder {
            @interface Null {
            }

            @interface NonNull {
                @interface Path {
                    @interface Empty {
                    }

                    @interface NotEmpty {
                        @interface Invalid {
                        }

                        @interface Valid {
                        }
                    }
                }

                @interface Name {
                    @interface Empty {
                    }

                    @interface NotEmpty {
                    }
                }
            }
        }

        @interface ExistingMusicFolders {

            @interface Equals {
            }

            @interface NonEquals {

                @interface NoConflict {
                }

                @interface Conflict {

                    @interface OldPathStartsWithNewPath {
                    }

                    @interface NewPathStartsWithOldPath {
                    }
                }
            }
        }

        @interface Results {
            @interface NotCreated {
            }

            @interface Created {
            }
        }
    }

    @Nested
    class CreateMusicFolderTest {

        @WithMockUser(username = ServiceMockUtils.ADMIN_NAME)
        @Test
        @CreateMusicFolderDecision.NewMusicFolder.Null
        @CreateMusicFolderDecision.Results.NotCreated
        void test00() throws Exception {
            MvcResult result = mockMvc
                .perform(MockMvcRequestBuilders.get("/" + ViewName.MUSIC_FOLDER_SETTINGS.value()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andReturn();
            assertNotNull(result);
            ModelAndView modelAndView = result.getModelAndView();
            assertEquals(VIEW_NAME, modelAndView.getViewName());

            MusicFolderSettingsCommand command = (MusicFolderSettingsCommand) modelAndView
                .getModelMap()
                .get(Attributes.Model.Command.VALUE);
            assertNotNull(command);
            controller.post(command, Mockito.mock(RedirectAttributes.class));
            verify(musicFolderRegistrar, never())
                .createMusicFolder(Mockito.any(Instant.class), anyString(), anyString(),
                        anyBoolean(), anyBoolean());
        }

        @WithMockUser(username = ServiceMockUtils.ADMIN_NAME)
        @Test
        @CreateMusicFolderDecision.NewMusicFolder.NonNull.Path.Empty
        @CreateMusicFolderDecision.Results.NotCreated
        void test01() throws Exception {
            MvcResult result = mockMvc
                .perform(MockMvcRequestBuilders.get("/" + ViewName.MUSIC_FOLDER_SETTINGS.value()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andReturn();
            assertNotNull(result);
            ModelAndView modelAndView = result.getModelAndView();
            assertEquals(VIEW_NAME, modelAndView.getViewName());

            MusicFolderSettingsCommand command = (MusicFolderSettingsCommand) modelAndView
                .getModelMap()
                .get(Attributes.Model.Command.VALUE);
            assertNotNull(command);

            MusicFolder musicFolder = new MusicFolder(0, "", "Music", true, now(), 0, false);
            MusicFolderInfo musicFolderInfo = new MusicFolderInfo(musicFolder);
            command.setNewMusicFolder(musicFolderInfo);
            controller.post(command, Mockito.mock(RedirectAttributes.class));
            verify(musicFolderRegistrar, never())
                .createMusicFolder(Mockito.any(Instant.class), anyString(), anyString(),
                        anyBoolean(), anyBoolean());
        }

        @WithMockUser(username = ServiceMockUtils.ADMIN_NAME)
        @Test
        @CreateMusicFolderDecision.NewMusicFolder.NonNull.Path.NotEmpty.Invalid
        @CreateMusicFolderDecision.Results.NotCreated
        void test02() throws Exception {
            MvcResult result = mockMvc
                .perform(MockMvcRequestBuilders.get("/" + ViewName.MUSIC_FOLDER_SETTINGS.value()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andReturn();
            assertNotNull(result);
            ModelAndView modelAndView = result.getModelAndView();
            assertEquals(VIEW_NAME, modelAndView.getViewName());

            MusicFolderSettingsCommand command = (MusicFolderSettingsCommand) modelAndView
                .getModelMap()
                .get(Attributes.Model.Command.VALUE);
            assertNotNull(command);

            MusicFolder musicFolder = new MusicFolder(0, "../hidden", "Music", true, now(), 0,
                    false);
            MusicFolderInfo musicFolderInfo = new MusicFolderInfo(musicFolder);
            command.setNewMusicFolder(musicFolderInfo);
            assertTrue(RootPathEntryGuard
                .validateFolderPath(StringUtils.trimToNull(command.getNewMusicFolder().getPath()))
                .isEmpty());

            controller.post(command, Mockito.mock(RedirectAttributes.class));
            verify(musicFolderRegistrar, never())
                .createMusicFolder(Mockito.any(Instant.class), anyString(), anyString(),
                        anyBoolean(), anyBoolean());
        }

        @WithMockUser(username = ServiceMockUtils.ADMIN_NAME)
        @Test
        @CreateMusicFolderDecision.NewMusicFolder.NonNull.Path.NotEmpty.Valid
        @CreateMusicFolderDecision.NewMusicFolder.NonNull.Name.Empty
        @CreateMusicFolderDecision.ExistingMusicFolders.NonEquals.NoConflict
        @CreateMusicFolderDecision.Results.Created
        void test04() throws Exception {
            MvcResult result = mockMvc
                .perform(MockMvcRequestBuilders.get("/" + ViewName.MUSIC_FOLDER_SETTINGS.value()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andReturn();
            assertNotNull(result);
            ModelAndView modelAndView = result.getModelAndView();
            assertEquals(VIEW_NAME, modelAndView.getViewName());

            MusicFolderSettingsCommand command = (MusicFolderSettingsCommand) modelAndView
                .getModelMap()
                .get(Attributes.Model.Command.VALUE);
            assertNotNull(command);
            assertEquals(0, musicFolderProvider.findAllMusicFoldersIncludingNonExisting().size());

            assertTrue(RootPathEntryGuard.validateFolderPath(StringUtils.trimToNull("")).isEmpty());
            assertTrue(RootPathEntryGuard
                .validateFolderPath(StringUtils.trimToNull("../Music"))
                .isEmpty());
            assertFalse(RootPathEntryGuard
                .validateFolderPath(StringUtils.trimToNull("Music"))
                .isEmpty());

            MusicFolder musicFolder = new MusicFolder(0, "Music", "", true, now(), 0, false);
            MusicFolderInfo musicFolderInfo = new MusicFolderInfo(musicFolder);
            command.setNewMusicFolder(musicFolderInfo);
            assertEquals("Music", command.getNewMusicFolder().getPath());

            controller.post(command, Mockito.mock(RedirectAttributes.class));

            verify(musicFolderRegistrar, times(1))
                .createMusicFolder(Mockito.any(Instant.class), anyString(), anyString(),
                        anyBoolean(), anyBoolean());
        }

        @WithMockUser(username = ServiceMockUtils.ADMIN_NAME)
        @Test
        @CreateMusicFolderDecision.NewMusicFolder.NonNull.Path.NotEmpty.Valid
        @CreateMusicFolderDecision.NewMusicFolder.NonNull.Name.NotEmpty
        @CreateMusicFolderDecision.ExistingMusicFolders.NonEquals.NoConflict
        @CreateMusicFolderDecision.Results.Created
        void test05() throws Exception {
            MvcResult result = mockMvc
                .perform(MockMvcRequestBuilders.get("/" + ViewName.MUSIC_FOLDER_SETTINGS.value()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andReturn();
            assertNotNull(result);
            ModelAndView modelAndView = result.getModelAndView();
            assertEquals(VIEW_NAME, modelAndView.getViewName());

            MusicFolderSettingsCommand command = (MusicFolderSettingsCommand) modelAndView
                .getModelMap()
                .get(Attributes.Model.Command.VALUE);
            assertNotNull(command);
            assertEquals(0, musicFolderProvider.findAllMusicFoldersIncludingNonExisting().size());

            assertTrue(RootPathEntryGuard.validateFolderPath(StringUtils.trimToNull("")).isEmpty());
            assertTrue(RootPathEntryGuard
                .validateFolderPath(StringUtils.trimToNull("../Music"))
                .isEmpty());
            assertFalse(RootPathEntryGuard
                .validateFolderPath(StringUtils.trimToNull("Music"))
                .isEmpty());

            MusicFolder musicFolder = new MusicFolder(0, "Music", "Music", true, now(), 0, false);
            MusicFolderInfo musicFolderInfo = new MusicFolderInfo(musicFolder);
            command.setNewMusicFolder(musicFolderInfo);
            assertEquals("Music", command.getNewMusicFolder().getPath());

            controller.post(command, Mockito.mock(RedirectAttributes.class));

            verify(musicFolderRegistrar, times(1))
                .createMusicFolder(Mockito.any(Instant.class), anyString(), anyString(),
                        anyBoolean(), anyBoolean());
        }

        @WithMockUser(username = ServiceMockUtils.ADMIN_NAME)
        @Test
        @CreateMusicFolderDecision.NewMusicFolder.NonNull.Path.NotEmpty.Valid
        @CreateMusicFolderDecision.NewMusicFolder.NonNull.Name.NotEmpty
        @CreateMusicFolderDecision.ExistingMusicFolders.Equals
        @CreateMusicFolderDecision.Results.NotCreated
        void test06() throws Exception {
            MvcResult result = mockMvc
                .perform(MockMvcRequestBuilders.get("/" + ViewName.MUSIC_FOLDER_SETTINGS.value()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andReturn();
            assertNotNull(result);
            ModelAndView modelAndView = result.getModelAndView();
            assertEquals(VIEW_NAME, modelAndView.getViewName());

            MusicFolderSettingsCommand command = (MusicFolderSettingsCommand) modelAndView
                .getModelMap()
                .get(Attributes.Model.Command.VALUE);
            assertNotNull(command);

            MusicFolder musicFolder = new MusicFolder(0, "Music", "Music", true, now(), 0, false);
            when(musicFolderProvider.findAllMusicFoldersIncludingNonExisting())
                .thenReturn(List.of(musicFolder));
            assertEquals(1, musicFolderProvider.findAllMusicFoldersIncludingNonExisting().size());

            assertTrue(RootPathEntryGuard.validateFolderPath(StringUtils.trimToNull("")).isEmpty());
            assertTrue(RootPathEntryGuard
                .validateFolderPath(StringUtils.trimToNull("../Music"))
                .isEmpty());
            assertFalse(RootPathEntryGuard
                .validateFolderPath(StringUtils.trimToNull("Music"))
                .isEmpty());

            MusicFolderInfo musicFolderInfo = new MusicFolderInfo(musicFolder);
            command.setNewMusicFolder(musicFolderInfo);
            assertEquals("Music", command.getNewMusicFolder().getPath());

            assertEquals(musicFolder.toPath(), Path.of(command.getNewMusicFolder().getPath()));

            controller.post(command, Mockito.mock(RedirectAttributes.class));

            verify(musicFolderRegistrar, never())
                .createMusicFolder(Mockito.any(Instant.class), anyString(), anyString(),
                        anyBoolean(), anyBoolean());
        }

        @WithMockUser(username = ServiceMockUtils.ADMIN_NAME)
        @Test
        @CreateMusicFolderDecision.NewMusicFolder.NonNull.Path.NotEmpty.Valid
        @CreateMusicFolderDecision.NewMusicFolder.NonNull.Name.NotEmpty
        @CreateMusicFolderDecision.ExistingMusicFolders.NonEquals.Conflict.NewPathStartsWithOldPath
        @CreateMusicFolderDecision.Results.NotCreated
        void test07() throws Exception {
            MvcResult result = mockMvc
                .perform(MockMvcRequestBuilders.get("/" + ViewName.MUSIC_FOLDER_SETTINGS.value()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andReturn();
            assertNotNull(result);
            ModelAndView modelAndView = result.getModelAndView();
            assertEquals(VIEW_NAME, modelAndView.getViewName());

            MusicFolderSettingsCommand command = (MusicFolderSettingsCommand) modelAndView
                .getModelMap()
                .get(Attributes.Model.Command.VALUE);
            assertNotNull(command);

            MusicFolder newMusicFolder = new MusicFolder(0, "Music", "Music1", true, now(), 0,
                    false);
            MusicFolder oldMusicFolder = new MusicFolder(1, "Music/sub", "Music2", true, now(), 0,
                    false);
            when(musicFolderProvider.findAllMusicFoldersIncludingNonExisting())
                .thenReturn(List.of(oldMusicFolder));
            assertEquals(1, musicFolderProvider.findAllMusicFoldersIncludingNonExisting().size());

            MusicFolderInfo musicFolderInfo = new MusicFolderInfo(newMusicFolder);
            command.setNewMusicFolder(musicFolderInfo);

            assertTrue(oldMusicFolder.toPath().startsWith(newMusicFolder.toPath()));
            assertFalse(newMusicFolder.toPath().startsWith(oldMusicFolder.toPath()));

            controller.post(command, Mockito.mock(RedirectAttributes.class));

            verify(musicFolderRegistrar, never())
                .createMusicFolder(Mockito.any(Instant.class), anyString(), anyString(),
                        anyBoolean(), anyBoolean());
        }

        @WithMockUser(username = ServiceMockUtils.ADMIN_NAME)
        @Test
        @CreateMusicFolderDecision.NewMusicFolder.NonNull.Path.NotEmpty.Valid
        @CreateMusicFolderDecision.NewMusicFolder.NonNull.Name.NotEmpty
        @CreateMusicFolderDecision.ExistingMusicFolders.NonEquals.Conflict.OldPathStartsWithNewPath
        @CreateMusicFolderDecision.Results.NotCreated
        void test08() throws Exception {
            MvcResult result = mockMvc
                .perform(MockMvcRequestBuilders.get("/" + ViewName.MUSIC_FOLDER_SETTINGS.value()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andReturn();
            assertNotNull(result);
            ModelAndView modelAndView = result.getModelAndView();
            assertEquals(VIEW_NAME, modelAndView.getViewName());

            MusicFolderSettingsCommand command = (MusicFolderSettingsCommand) modelAndView
                .getModelMap()
                .get(Attributes.Model.Command.VALUE);
            assertNotNull(command);

            MusicFolder newMusicFolder = new MusicFolder(0, "Music/sub", "Music1", true, now(), 0,
                    false);
            MusicFolder oldMusicFolder = new MusicFolder(1, "Music", "Music2", true, now(), 0,
                    false);
            when(musicFolderProvider.findAllMusicFoldersIncludingNonExisting())
                .thenReturn(List.of(oldMusicFolder));
            assertEquals(1, musicFolderProvider.findAllMusicFoldersIncludingNonExisting().size());

            MusicFolderInfo musicFolderInfo = new MusicFolderInfo(newMusicFolder);
            command.setNewMusicFolder(musicFolderInfo);

            assertTrue(newMusicFolder.toPath().startsWith(oldMusicFolder.toPath()));
            assertFalse(oldMusicFolder.toPath().startsWith(newMusicFolder.toPath()));

            controller.post(command, Mockito.mock(RedirectAttributes.class));

            verify(musicFolderRegistrar, never())
                .createMusicFolder(Mockito.any(Instant.class), anyString(), anyString(),
                        anyBoolean(), anyBoolean());
        }

        @WithMockUser(username = ServiceMockUtils.ADMIN_NAME)
        @Test
        @CreateMusicFolderDecision.NewMusicFolder.NonNull.Path.NotEmpty.Valid
        @CreateMusicFolderDecision.NewMusicFolder.NonNull.Name.NotEmpty
        @CreateMusicFolderDecision.ExistingMusicFolders.NonEquals.NoConflict
        @CreateMusicFolderDecision.Results.Created
        void test09() throws Exception {
            MvcResult result = mockMvc
                .perform(MockMvcRequestBuilders.get("/" + ViewName.MUSIC_FOLDER_SETTINGS.value()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andReturn();
            assertNotNull(result);
            ModelAndView modelAndView = result.getModelAndView();
            assertEquals(VIEW_NAME, modelAndView.getViewName());

            MusicFolderSettingsCommand command = (MusicFolderSettingsCommand) modelAndView
                .getModelMap()
                .get(Attributes.Model.Command.VALUE);
            assertNotNull(command);

            MusicFolder newMusicFolder = new MusicFolder(0, "Music1", "Music1", true, now(), 0,
                    false);
            MusicFolder oldMusicFolder = new MusicFolder(1, "Music2", "Music2", true, now(), 0,
                    false);
            when(musicFolderProvider.findAllMusicFoldersIncludingNonExisting())
                .thenReturn(List.of(oldMusicFolder));
            assertEquals(1, musicFolderProvider.findAllMusicFoldersIncludingNonExisting().size());

            MusicFolderInfo musicFolderInfo = new MusicFolderInfo(newMusicFolder);
            command.setNewMusicFolder(musicFolderInfo);

            assertNotEquals(newMusicFolder.toPath(), oldMusicFolder.toPath());
            assertFalse(newMusicFolder.toPath().startsWith(oldMusicFolder.toPath()));
            assertFalse(oldMusicFolder.toPath().startsWith(newMusicFolder.toPath()));

            controller.post(command, Mockito.mock(RedirectAttributes.class));

            verify(musicFolderRegistrar, times(1))
                .createMusicFolder(Mockito.any(Instant.class), anyString(), anyString(),
                        anyBoolean(), anyBoolean());
        }
    }

    @Order(6)
    @WithMockUser(username = ServiceMockUtils.ADMIN_NAME)
    @Test
    void testUpdateAndDelteMusicFolder() throws Exception {
        MvcResult result = mockMvc
            .perform(MockMvcRequestBuilders.get("/" + ViewName.MUSIC_FOLDER_SETTINGS.value()))
            .andExpect(MockMvcResultMatchers.status().isOk())
            .andReturn();
        assertNotNull(result);
        ModelAndView modelAndView = result.getModelAndView();
        assertEquals(VIEW_NAME, modelAndView.getViewName());

        MusicFolderSettingsCommand command = (MusicFolderSettingsCommand) modelAndView
            .getModelMap()
            .get(Attributes.Model.Command.VALUE);
        assertNotNull(command);

        MusicFolder musicFolder1 = new MusicFolder(99,
                MusicFolderTestDataUtils.resolveMusicFolderPath(), "Music", true, now(), 1, false);
        MusicFolderInfo musicFolderInfo1 = new MusicFolderInfo(musicFolder1);
        musicFolderInfo1.setDelete(true);
        MusicFolder musicFolder2 = new MusicFolder(98,
                MusicFolderTestDataUtils.resolveMusic2FolderPath(), "Music2", true, now(), 2,
                false);
        MusicFolderInfo musicFolderInfo2 = new MusicFolderInfo(musicFolder2);
        command.setMusicFolders(Arrays.asList(musicFolderInfo1, musicFolderInfo2));

        // Case where the registered path is deleted on the web page
        MusicFolder musicFolder3 = new MusicFolder(97,
                MusicFolderTestDataUtils.resolveMusic3FolderPath(), null, true, now(), 3, false);
        MusicFolderInfo musicFolderInfo3 = new MusicFolderInfo(musicFolder3);
        musicFolderInfo3.setPath(null);
        // Cases that do not (already) exist. Update will be executed but will be
        // ignored in Dao.
        MusicFolder musicFolder4 = new MusicFolder(95, "UnknownPath", "Music4", true, now(), 4,
                false);
        MusicFolderInfo musicFolderInfo4 = new MusicFolderInfo(musicFolder4);

        command
            .setMusicFolders(Arrays
                .asList(musicFolderInfo1, musicFolderInfo2, musicFolderInfo3, musicFolderInfo4));

        ArgumentCaptor<Integer> captorDelete = ArgumentCaptor.forClass(int.class);
        doNothing()
            .when(musicFolderRegistrar)
            .delete(Mockito.any(Instant.class), captorDelete.capture());
        doNothing()
            .when(musicFolderRegistrar)
            .updateMusicFolder(Mockito.any(Instant.class), anyInt(), anyString(), anyString(),
                    anyBoolean(), anyBoolean());
        RedirectAttributes redirectAttributes = Mockito.mock(RedirectAttributes.class);
        controller.post(command, redirectAttributes);

        assertEquals(captorDelete.getValue(), musicFolder1.id());
        verify(musicFolderRegistrar, times(2))
            .updateMusicFolder(Mockito.any(Instant.class), anyInt(), anyString(), anyString(),
                    anyBoolean(), anyBoolean());
    }

    @Order(11)
    @Test
    @WithMockUser(username = ServiceMockUtils.ADMIN_NAME)
    void testIfIgnoreFileTimestamps() throws Exception {
        ArgumentCaptor<Boolean> captor = ArgumentCaptor.forClass(Boolean.class);
        settingsFacade = SettingsFacadeBuilder
            .create()
            .captureBoolean(SKeys.musicFolder.scan.ignoreFileTimestamps, captor)
            .build();
        init();

        MusicFolderSettingsCommand command = (MusicFolderSettingsCommand) mockMvc
            .perform(MockMvcRequestBuilders.get("/" + ViewName.MUSIC_FOLDER_SETTINGS.value()))
            .andReturn()
            .getModelAndView()
            .getModelMap()
            .get(Attributes.Model.Command.VALUE);
        assertFalse(command.isIgnoreFileTimestamps());

        command.setIgnoreFileTimestamps(true);
        controller.post(command, Mockito.mock(RedirectAttributes.class));
        assertTrue(captor.getValue());

        captor = ArgumentCaptor.forClass(Boolean.class);
        settingsFacade = SettingsFacadeBuilder
            .create()
            .captureBoolean(SKeys.musicFolder.scan.ignoreFileTimestamps, captor)
            .build();
        init();
        command.setIgnoreFileTimestamps(false);
        controller.post(command, Mockito.mock(RedirectAttributes.class));
        assertFalse(captor.getValue());
    }

    @Documented
    private @interface ToMusicFolderDecisions {
        @interface Conditions {
            @interface MusicFolderInfo {
                @interface Path {
                    @interface Null {
                    }

                    @interface NonNull {
                        @interface Root {
                        }

                        @interface Invalid {
                        }

                        @interface Traversal {
                        }

                        @interface NonTraversal {

                            @interface OldPathStartWithNewPath {

                            }

                            @interface NewPathStartWithOldPath {

                            }

                            @interface NonDuplication {

                            }

                            @interface Equals {

                            }
                        }
                    }

                    @interface DirName {
                        @interface Null {
                        }

                        @interface NonNull {
                        }
                    }

                }

                @interface Name {
                    @interface Null {
                    }

                    @interface NonNull {
                    }
                }
            }
        }

        @interface Results {
            @interface Empty {
            }

            @interface NotEmpty {
            }
        }
    }

    @Nested
    class ToMusicFolderTest {

        @ToMusicFolderDecisions.Conditions.MusicFolderInfo.Path.Null
        @ToMusicFolderDecisions.Results.Empty
        @Test
        void c01() {
            MusicFolderInfo info = new MusicFolderInfo();
            assertTrue(controller.toMusicFolder(info).isEmpty());
        }

        @ToMusicFolderDecisions.Conditions.MusicFolderInfo.Path.NonNull.Traversal
        @ToMusicFolderDecisions.Results.Empty
        @Test
        void c02() {
            MusicFolderInfo info = new MusicFolderInfo();
            String path = "foo/../../bar";
            info.setPath(path);
            assertTrue(controller.toMusicFolder(info).isEmpty());
        }

        @ToMusicFolderDecisions.Conditions.MusicFolderInfo.Path.NonNull.NonTraversal.OldPathStartWithNewPath
        @ToMusicFolderDecisions.Results.Empty
        @Test
        void c03() {
            List<MusicFolder> oldMusicFolders = Arrays
                .asList(new MusicFolder(0, "/jpsonic", "old", false, null, 0, false));
            when(musicFolderProvider.findAllMusicFoldersIncludingNonExisting())
                .thenReturn(oldMusicFolders);
            MusicFolderInfo info = new MusicFolderInfo();
            String path = "/jpsonic/subDirectory";
            info.setPath(path);
            assertTrue(controller.toMusicFolder(info).isEmpty());
        }

        @ToMusicFolderDecisions.Conditions.MusicFolderInfo.Path.NonNull.NonTraversal.NewPathStartWithOldPath
        @ToMusicFolderDecisions.Results.Empty
        @Test
        void c04() {
            List<MusicFolder> oldMusicFolders = Arrays
                .asList(new MusicFolder(0, "/jpsonic/subDirectory", "old", false, null, 0, false));
            when(musicFolderProvider.findAllMusicFoldersIncludingNonExisting())
                .thenReturn(oldMusicFolders);
            MusicFolderInfo info = new MusicFolderInfo();
            String path = "/jpsonic";
            info.setPath(path);
            assertTrue(controller.toMusicFolder(info).isEmpty());
        }

        @ToMusicFolderDecisions.Conditions.MusicFolderInfo.Path.NonNull.NonTraversal.NonDuplication
        @ToMusicFolderDecisions.Conditions.MusicFolderInfo.Name.NonNull
        @ToMusicFolderDecisions.Results.NotEmpty
        @Ignore
        void c05() {
            // Obsolete due to design change; covered by createMusicFolder tests.
        }

        @ToMusicFolderDecisions.Conditions.MusicFolderInfo.Path.NonNull.NonTraversal.Equals
        @ToMusicFolderDecisions.Conditions.MusicFolderInfo.Name.NonNull
        @ToMusicFolderDecisions.Results.NotEmpty
        @Ignore
        void c06() {
            // Obsolete due to design change; covered by createMusicFolder tests.
        }

        @ToMusicFolderDecisions.Conditions.MusicFolderInfo.Path.NonNull.NonTraversal.NonDuplication
        @ToMusicFolderDecisions.Conditions.MusicFolderInfo.Name.Null
        @ToMusicFolderDecisions.Conditions.MusicFolderInfo.Path.DirName.NonNull
        @ToMusicFolderDecisions.Results.NotEmpty
        @Ignore
        void c07() {
            // Obsolete due to design change; covered by createMusicFolder tests.
        }

        @ToMusicFolderDecisions.Conditions.MusicFolderInfo.Path.NonNull.Root
        @ToMusicFolderDecisions.Conditions.MusicFolderInfo.Name.Null
        @ToMusicFolderDecisions.Conditions.MusicFolderInfo.Path.DirName.Null
        @ToMusicFolderDecisions.Results.Empty
        @Test
        void c08() {
            MusicFolderInfo info = new MusicFolderInfo();
            String path = "/";
            info.setPath(path);
            assertTrue(controller.toMusicFolder(info).isEmpty());
        }

        @ToMusicFolderDecisions.Conditions.MusicFolderInfo.Path.NonNull.Invalid
        @ToMusicFolderDecisions.Conditions.MusicFolderInfo.Name.Null
        @ToMusicFolderDecisions.Conditions.MusicFolderInfo.Path.DirName.Null
        @ToMusicFolderDecisions.Results.Empty
        @EnabledOnOs(OS.WINDOWS)
        @Test
        void c09() {
            MusicFolderInfo info = new MusicFolderInfo();
            String path = "/:";
            info.setPath(path);
            assertTrue(controller.toMusicFolder(info).isEmpty());
        }
    }
}
