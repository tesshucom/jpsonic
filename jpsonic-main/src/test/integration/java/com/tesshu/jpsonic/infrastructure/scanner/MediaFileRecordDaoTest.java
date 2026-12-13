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
 * (C) 2018 tesshucom
 */

package com.tesshu.jpsonic.infrastructure.scanner;

import static com.tesshu.jpsonic.service.ServiceMockUtils.mock;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import com.tesshu.jpsonic.infrastructure.core.DisabledOnWindowsJdk21OrEarlier;
import com.tesshu.jpsonic.infrastructure.db.DaoOperations;
import com.tesshu.jpsonic.infrastructure.scanner.ArtistSortCandidate.TargetField;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

@SuppressWarnings({ "PMD.AvoidDuplicateLiterals", "PMD.TooManyStaticImports" })
@DisabledOnWindowsJdk21OrEarlier // Flaky Test on Windows Server
class MediaFileRecordDaoTest {

    @Nested
    class UnitTest {

        private DaoOperations daoOperations;
        private MediaFileRecordDao mediaFileRecordDao;

        @BeforeEach
        void setup() {
            daoOperations = mock(DaoOperations.class);
            mediaFileRecordDao = new MediaFileRecordDao(daoOperations);
        }

        @Test
        void updateArtistSortTest() {
            ArtistSortCandidate artist = new ArtistSortCandidate("artist", "artistSort", 1,
                    "DIRECTORY", TargetField.ARTIST.getValue());
            artist.setMusicIndex("A");

            List<ArtistSortCandidate> cands = List.of(artist);
            ArgumentCaptor<String> queryCaptor = ArgumentCaptor.forClass(String.class);
            ArgumentCaptor<Object[]> argCaptor = ArgumentCaptor.forClass(Object[].class);
            Mockito
                .when(daoOperations.update(queryCaptor.capture(), argCaptor.capture()))
                .thenReturn(0);
            mediaFileRecordDao.updateArtistSort(cands);
            assertEquals(
                    "update media_file set artist_reading=?, artist_sort=?, music_index = ? where id = ?",
                    queryCaptor.getValue());
            assertEquals(1, argCaptor.getAllValues().size());
            assertEquals(4, argCaptor.getValue().length);

            ArtistSortCandidate artistOfSong = new ArtistSortCandidate("artist", "artistSort", 1,
                    "MUSIC", TargetField.ARTIST.getValue());
            cands = List.of(artistOfSong);
            queryCaptor = ArgumentCaptor.forClass(String.class);
            argCaptor = ArgumentCaptor.forClass(Object[].class);
            Mockito
                .when(daoOperations.update(queryCaptor.capture(), argCaptor.capture()))
                .thenReturn(0);
            mediaFileRecordDao.updateArtistSort(cands);
            assertEquals("update media_file set artist_reading=?, artist_sort=? where id = ?",
                    queryCaptor.getValue());
            assertEquals(1, argCaptor.getAllValues().size());
            assertEquals(3, argCaptor.getValue().length);

            ArtistSortCandidate albumArtist = new ArtistSortCandidate("albumArtist",
                    "albumArtistSort", 1, "MUSIC", TargetField.ALBUM_ARTIST.getValue());
            cands = List.of(artistOfSong, albumArtist);
            queryCaptor = ArgumentCaptor.forClass(String.class);
            argCaptor = ArgumentCaptor.forClass(Object[].class);
            Mockito
                .when(daoOperations.update(queryCaptor.capture(), argCaptor.capture()))
                .thenReturn(0);
            mediaFileRecordDao.updateArtistSort(cands);
            assertEquals("""
                    update media_file \
                    set artist_reading=?, artist_sort=?, album_artist_reading=?, \
                    album_artist_sort=?, \
                    children_last_updated = ? \
                    where id = ?\
                    """, queryCaptor.getValue());
            assertEquals(1, argCaptor.getAllValues().size());
            assertEquals(6, argCaptor.getValue().length);

            ArtistSortCandidate composer = new ArtistSortCandidate("albumArtist", "albumArtistSort",
                    1, "MUSIC", TargetField.COMPOSER.getValue());
            cands = List.of(artistOfSong, albumArtist, composer);
            queryCaptor = ArgumentCaptor.forClass(String.class);
            argCaptor = ArgumentCaptor.forClass(Object[].class);
            Mockito
                .when(daoOperations.update(queryCaptor.capture(), argCaptor.capture()))
                .thenReturn(0);
            mediaFileRecordDao.updateArtistSort(cands);
            assertEquals("""
                    update media_file \
                    set artist_reading=?, artist_sort=?, \
                    album_artist_reading=?, album_artist_sort=?, children_last_updated = ?, \
                    composer_sort=? \
                    where id = ?\
                    """, queryCaptor.getValue());
            assertEquals(1, argCaptor.getAllValues().size());
            assertEquals(7, argCaptor.getValue().length);
        }
    }
}
