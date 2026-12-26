package app.morphe.extension.snapchat;

import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ContactFilterTest {
    @Before
    public void reset() {
        ContactFilter.resetForTest();
    }

    @Test
    public void leavesSqlUntouchedWhenDisabledOrNotFriendOrFeed() {
        String sql = "SELECT * FROM Friend WHERE added = 1";
        assertEquals(sql, ContactFilter.rewrite(sql));

        ContactFilter.enable(ContactFilter.MY_AI);
        String other = "SELECT * FROM Story WHERE _id = 1";
        assertEquals(other, ContactFilter.rewrite(other));
    }

    @Test
    public void rewritesFriendAndFeedQueriesWhilePreservingGroupsAndSingleLookups() {
        ContactFilter.enable(ContactFilter.MY_AI | ContactFilter.TEAM_SNAPCHAT);

        String friend = ContactFilter.rewrite("SELECT * FROM Friend AS f WHERE f.added = 1");
        assertTrue(friend.contains("FROM (SELECT * FROM Friend WHERE COALESCE(username, '') NOT IN ('myai','teamsnapchat')"));
        assertTrue(friend.contains("b42f1f70-5a8b-4c53-8c25-34e7ec9e6781"));
        assertTrue(friend.contains("84ee8839-3911-492d-8b94-72dd80f3713a"));
        assertTrue(friend.contains(") AS f WHERE f.added = 1"));

        String feed = ContactFilter.rewrite("SELECT * FROM Feed ORDER BY lastInteraction DESC");
        assertTrue(feed.contains("friendRowId IS NULL OR friendRowId IN (SELECT _id FROM Friend WHERE "));

        String lookup = "SELECT * FROM Friend WHERE userId = ?";
        assertEquals(lookup, ContactFilter.rewrite(lookup));

        String byUsername = "SELECT * FROM FriendWithUsername WHERE username = ?";
        assertEquals(byUsername, ContactFilter.rewrite(byUsername));
    }

    @Test
    public void filtersOnlyEnabledAccount() {
        ContactFilter.enable(ContactFilter.TEAM_SNAPCHAT);
        String friend = ContactFilter.rewrite("SELECT * FROM Friend");
        assertTrue(friend.contains("'teamsnapchat'"));
        assertFalse(friend.contains("'myai'"));
    }
}
