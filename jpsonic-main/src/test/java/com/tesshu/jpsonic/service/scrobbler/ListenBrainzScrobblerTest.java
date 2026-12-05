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
 * (C) 2023 tesshucom
 */

package com.tesshu.jpsonic.service.scrobbler;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.concurrent.ExecutionException;

import com.tesshu.jpsonic.infrastructure.db.DatabaseTimeTestUtils;
import com.tesshu.jpsonic.persistence.api.entity.MediaFile;
import com.tesshu.jpsonic.service.scrobbler.ListenBrainzScrobbler.RegistrationData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class ListenBrainzScrobblerTest {

    private ListenBrainzScrobbler scrobbler;

    @BeforeEach
    void setUp() {
        ObjectMapper mapper = JsonMapper.builder().build();
        scrobbler = new ListenBrainzScrobbler(mapper, DatabaseTimeTestUtils.createDatabaseTime());
    }

    @Test
    void testSubmit() {
        MediaFile mediaFile = new MediaFile();
        mediaFile.setArtist("artist");
        mediaFile.setAlbumName("album");
        mediaFile.setTitle("title");
        mediaFile.setMusicBrainzReleaseId("musicBrainzReleaseId");
        mediaFile.setMusicBrainzRecordingId("musicBrainzRecordingId");
        mediaFile.setTrackNumber(1);

        RegistrationData data = new RegistrationData(mediaFile, "token", true,
                DatabaseTimeTestUtils.now(), DatabaseTimeTestUtils::now);
        boolean result;
        try {
            result = scrobbler.submit(data);
        } catch (ExecutionException e) {
            // The ListenBrainz API rejects invalid tokens and may throw an exception.
            // Any exception is treated as a submission failure, which is the expected
            // outcome here.
            result = false;
        }
        assertFalse(result);
    }
}
