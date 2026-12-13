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

package com.tesshu.jpsonic.ajax;

import static com.tesshu.jpsonic.infrastructure.db.DatabaseTimeTestUtils.now;
import static org.junit.Assert.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.util.ObjectUtils.isEmpty;

import java.util.Arrays;
import java.util.List;

import com.tesshu.jpsonic.domain.model.MusicFolder;
import com.tesshu.jpsonic.domain.provider.resource.MusicFolderProvider;
import com.tesshu.jpsonic.feature.i18n.AirsonicLocaleResolver;
import com.tesshu.jpsonic.infrastructure.db.DatabaseTimeTestUtils;
import com.tesshu.jpsonic.infrastructure.scanner.AbstractNeedsScan;
import com.tesshu.jpsonic.persistence.api.entity.MediaFile;
import com.tesshu.jpsonic.persistence.api.repository.MediaFileDao;
import com.tesshu.jpsonic.persistence.core.entity.UserSettings;
import com.tesshu.jpsonic.persistence.param.ShuffleSelectionParam;
import com.tesshu.jpsonic.service.LastFmService;
import com.tesshu.jpsonic.service.MediaFileService;
import com.tesshu.jpsonic.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.context.support.WithMockUser;

@SuppressWarnings("PMD.TooManyStaticImports")
class MultiServiceTest extends AbstractNeedsScan {

    private static final String ADMIN_NAME = "admin";

    @Autowired
    private MusicFolderProvider musicFolderProvider;
    @Autowired
    private MediaFileService mediaFileService;
    @Autowired
    private LastFmService lastFmService;
    @Autowired
    private UserService userService;
    @Autowired
    private AirsonicLocaleResolver airsonicLocaleResolver;
    @Autowired
    private MediaFileDao mediaFileDao;

    private MultiService multiService;
    private List<MusicFolder> musicFolders;

    @Override
    public List<MusicFolder> getMusicFolders() {
        if (isEmpty(musicFolders)) {
            musicFolders = Arrays
                .asList(new MusicFolder(1, resolveBaseMediaPath("Music"), "Music", true, now(), 1,
                        false));
        }
        return musicFolders;
    }

    @BeforeEach
    void setup() {
        populateDatabaseOnlyOnce();
        multiService = new MultiService(musicFolderProvider, userService, mediaFileService,
                lastFmService, airsonicLocaleResolver, AjaxMockUtils.mock(AjaxHelper.class),
                DatabaseTimeTestUtils.createDatabaseTime());
    }

    @WithMockUser(username = ADMIN_NAME)
    @Test
    void testGetArtistInfo() {
        ShuffleSelectionParam criteria = new ShuffleSelectionParam(1, null, null, null,
                musicFolders);
        MediaFile song = mediaFileDao.getRandomSongs(criteria, ADMIN_NAME).get(0);
        MediaFile artist = mediaFileDao.getSongsByArtist(song.getArtist(), 0, 1).get(0);
        assertNotNull(multiService.getArtistInfo(artist.getId(), 1, 20));
    }

    @WithMockUser(username = ADMIN_NAME)
    @Test
    void testSetCloseDrawer() {
        UserSettings userSettings = userService.getUserSettings(ADMIN_NAME);
        assertFalse(userSettings.isCloseDrawer());
        multiService.setCloseDrawer(true);
        userSettings = userService.getUserSettings(ADMIN_NAME);
        assertTrue(userSettings.isCloseDrawer());
    }
}
