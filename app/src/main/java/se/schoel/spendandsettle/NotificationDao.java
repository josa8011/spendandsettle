package se.schoel.spendandsettle;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import java.util.List;

@Dao
public interface NotificationDao {
    @Insert
    long insert(SavedNotification notification);

    @Query("SELECT * FROM notifications ORDER BY timestamp DESC")
    List<SavedNotification> getAll();

    @Query("UPDATE notifications SET isSent = 1 WHERE id = :id")
    void markAsSent(long id);

    @Query("DELETE FROM notifications WHERE id = :id")
    void deleteById(long id);

    @Query("UPDATE notifications SET text = :text, parsedAmount = :amount WHERE id = :id")
    void updateFields(long id, String text, String amount);

    @Query("UPDATE notifications SET isDone = :done WHERE id = :id")
    void setDone(long id, boolean done);
}
