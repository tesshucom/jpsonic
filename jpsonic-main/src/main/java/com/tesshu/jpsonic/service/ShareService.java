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
 * (C) 2009 Sindre Mehus
 * (C) 2016 Airsonic Authors
 * (C) 2018 tesshucom
 */

package com.tesshu.jpsonic.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.tesshu.jpsonic.infrastructure.db.DatabaseTime;
import com.tesshu.jpsonic.persistence.api.entity.MediaFile;
import com.tesshu.jpsonic.persistence.api.entity.MusicFolder;
import com.tesshu.jpsonic.persistence.api.entity.Share;
import com.tesshu.jpsonic.persistence.api.repository.ShareDao;
import com.tesshu.jpsonic.persistence.core.entity.User;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.commons.text.RandomStringGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Provides services for sharing media.
 *
 * @author Sindre Mehus
 *
 * @see Share
 */
@Service
public class ShareService {

    private static final Logger LOG = LoggerFactory.getLogger(ShareService.class);

    private final ShareDao shareDao;
    private final UserService userService;
    private final MediaFileService mediaFileService;
    private final JWTSecurityService jwtSecurityService;
    private final DatabaseTime databaseTime;

    public ShareService(ShareDao shareDao, UserService userService,
            MediaFileService mediaFileService, JWTSecurityService jwtSecurityService,
            DatabaseTime databaseTime) {
        super();
        this.shareDao = shareDao;
        this.userService = userService;
        this.mediaFileService = mediaFileService;
        this.jwtSecurityService = jwtSecurityService;
        this.databaseTime = databaseTime;
    }

    public List<Share> getAllShares() {
        return shareDao.getAllShares();
    }

    public List<Share> getSharesForUser(User user) {
        List<Share> result = new ArrayList<>();
        for (Share share : getAllShares()) {
            if (user.isAdminRole() || Objects.equals(user.getUsername(), share.getUsername())) {
                result.add(share);
            }
        }
        return result;
    }

    public Share getShareById(int id) {
        return shareDao.getShareById(id);
    }

    public Share getShareByName(String name) {
        return shareDao.getShareByName(name);
    }

    public List<MediaFile> getSharedFiles(int id, List<MusicFolder> musicFolders) {
        List<MediaFile> result = new ArrayList<>();
        for (String path : shareDao.getSharedFiles(id, musicFolders)) {
            try {
                MediaFile mediaFile = mediaFileService.getMediaFile(path);
                if (mediaFile != null) {
                    result.add(mediaFile);
                }
            } catch (SecurityException e) {
                if (LOG.isErrorEnabled()) {
                    LOG.error("Error in getSharedFiles(int, List<MusicFolder>).", e);
                }
            }
        }
        return result;
    }

    public Share createShare(HttpServletRequest request, List<MediaFile> files) {

        RandomStringGenerator generator = new RandomStringGenerator.Builder()
            .withinRange(new char[] { 'a', 'z' }, new char[] { 'A', 'Z' })
            .get();
        String random = generator.generate(5);

        Instant now = databaseTime.now();
        Share share = new Share();
        share.setName(random);
        share.setCreated(now);
        share.setUsername(userService.getCurrentUsername(request));
        share.setExpires(now.plus(365, ChronoUnit.DAYS));
        shareDao.createShare(share);
        for (MediaFile file : files) {
            shareDao.createSharedFiles(share.getId(), file.getPathString());
        }
        if (LOG.isInfoEnabled()) {
            LOG.info("Created share '" + share.getName() + "' with " + files.size() + " file(s).");
        }

        return share;
    }

    public void updateShare(Share share) {
        shareDao.updateShare(share);
    }

    public void deleteShare(int id) {
        shareDao.deleteShare(id);
    }

    public String getShareUrl(HttpServletRequest request, Share share) {
        String shareUrl = NetworkUtils.getBaseUrl(request) + "ext/share/" + share.getName();
        return jwtSecurityService
            .addJWTToken(UriComponentsBuilder.fromUriString(shareUrl), share.getExpires())
            .build()
            .toUriString();
    }
}
