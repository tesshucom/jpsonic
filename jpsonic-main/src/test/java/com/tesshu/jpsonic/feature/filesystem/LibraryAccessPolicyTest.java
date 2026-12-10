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
 * (C) 2026 tesshucom
 */

package com.tesshu.jpsonic.feature.filesystem;

import static com.tesshu.jpsonic.service.ServiceMockUtils.mock;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.nio.file.Path;
import java.util.Arrays;

import com.tesshu.jpsonic.domain.model.MediaFile;
import com.tesshu.jpsonic.domain.model.MusicFolder;
import com.tesshu.jpsonic.domain.provider.resource.MediaFileProvider;
import com.tesshu.jpsonic.domain.provider.resource.MusicFolderProvider;
import com.tesshu.jpsonic.infrastructure.filesystem.LibraryAccessPolicy;
import com.tesshu.jpsonic.infrastructure.filesystem.PathInspector;
import com.tesshu.jpsonic.infrastructure.settings.SKeys;
import com.tesshu.jpsonic.infrastructure.settings.SettingsFacade;
import com.tesshu.jpsonic.infrastructure.settings.SettingsFacadeBuilder;
import org.junit.Ignore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@SuppressWarnings("PMD.AvoidDuplicateLiterals")
class LibraryAccessPolicyTest {

    private SettingsFacade settingsFacade;
    private LibraryAccessPolicy service;
    private PathInspector pathInspector;
    private MusicFolderProvider musicFolderProvider;
    private MediaFileProvider mediaFileProvider;

    @BeforeEach
    void setup() {
        settingsFacade = SettingsFacadeBuilder.create().build();
        pathInspector = new PathInspector();
        musicFolderProvider = mock(MusicFolderProvider.class);
        mediaFileProvider = mock(MediaFileProvider.class);
    }

    @Ignore
    void init() {
        service = new LibraryAccessPolicy(settingsFacade, pathInspector, musicFolderProvider,
                mediaFileProvider);
    }

    @Test
    void testCanWriteCoverArt() {
        settingsFacade = SettingsFacadeBuilder
            .create()
            .withString(SKeys.podcast.folder, "")
            .build();
        init();
        assertThrows(IllegalArgumentException.class, () -> service.canWriteCoverArt(null));
        assertThrows(IllegalArgumentException.class, () -> service.canWriteCoverArt(Path.of("/")));
        assertFalse(service.canWriteCoverArt(Path.of("")));
        when(musicFolderProvider.findAllMusicFolders())
            .thenReturn(Arrays.asList(new MusicFolder(0, "/test", "test", true, null, 0, false)));
        assertTrue(service.canWriteCoverArt(Path.of("/test/cover.jpg")));
    }

    @Test
    void testCanWritePodcastEpisode() {
        settingsFacade = SettingsFacadeBuilder
            .create()
            .withString(SKeys.podcast.folder, "")
            .build();
        init();

        assertThrows(IllegalArgumentException.class, () -> service.canWritePodcastEpisode(null));
        assertThrows(IllegalArgumentException.class,
                () -> service.canWritePodcastEpisode(Path.of("/")));
        assertFalse(service.canWritePodcastEpisode(Path.of("")));
        assertFalse(service.canWritePodcastEpisode(Path.of("/test/cover.jpg")));

        when(musicFolderProvider.findAllMusicFolders())
            .thenReturn(Arrays.asList(new MusicFolder(0, "/test", "test", true, null, 0, false)));
        assertFalse(service.canWritePodcastEpisode(Path.of("/test/cover.jpg")));

        settingsFacade = SettingsFacadeBuilder
            .create()
            .withString(SKeys.podcast.folder, "/test")
            .build();
        init();
        assertTrue(service.canWritePodcastEpisode(Path.of("/test/cover.jpg")));
    }

    @ParameterizedTest(name = "podcast={0}, accessible={1} -> {2}")
    // spotless:off
    @CsvSource({
            // Podcast: access is always allowed
            "true,  true,  true",
            "true,  false, true",
            // Non-podcast: access depends on the provider
            "false, true,  true",
            "false, false, false"
    })
    // spotless:on
    void testCanAccessMediaFile(boolean inPodcastFolder, boolean accessible, boolean expected) {
        SettingsFacade settingsFacade = SettingsFacadeBuilder.create().buildWithDefault();

        PathInspector pathInspector = mock(PathInspector.class);
        MusicFolderProvider musicFolderProvider = mock(MusicFolderProvider.class);
        MediaFileProvider mediaFileProvider = mock(MediaFileProvider.class);

        Path path = Path.of("/podcast/episode.mp3");

        when(settingsFacade.get(SKeys.podcast.folder)).thenReturn("/podcast");
        when(pathInspector.isWithinHierarchy(path.toString(), "/podcast"))
            .thenReturn(inPodcastFolder);
        when(mediaFileProvider.existsAccessibleMediaFile(anyString(), any()))
            .thenReturn(accessible);

        LibraryAccessPolicy policy = new LibraryAccessPolicy(settingsFacade, pathInspector,
                musicFolderProvider, mediaFileProvider);

        MediaFile mediaFile = mock(MediaFile.class);
        when(mediaFile.toPath()).thenReturn(path);

        assertThat(policy.canAccessMediaFile("user", mediaFile)).isEqualTo(expected);
    }
}
