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

package com.tesshu.jpsonic.controller;

import com.tesshu.jpsonic.infrastructure.db.DatabaseTime;
import com.tesshu.jpsonic.persistence.core.entity.UserSettings;
import com.tesshu.jpsonic.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.ServletRequestUtils;

@Component
public class ViewAsListSelector {

    private final UserService userService;
    private final DatabaseTime databaseTime;

    public ViewAsListSelector(UserService userService, DatabaseTime databaseTime) {
        super();
        this.userService = userService;
        this.databaseTime = databaseTime;
    }

    public boolean isViewAsList(HttpServletRequest request, String username) {
        UserSettings userSettings = userService.getUserSettings(username);
        boolean viewAsList = ServletRequestUtils
            .getBooleanParameter(request, Attributes.Request.VIEW_AS_LIST.value(),
                    userSettings.isViewAsList());
        if (viewAsList != userSettings.isViewAsList()) {
            userSettings.setViewAsList(viewAsList);
            userSettings.setChanged(databaseTime.now());
            userService.updateUserSettings(userSettings);
        }
        return viewAsList;
    }
}
