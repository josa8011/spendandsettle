package se.schoel.spendandsettle;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "notifications")
public class SavedNotification {
    @PrimaryKey(autoGenerate = true)
    public long id;
    public String title;
    public String text;
    public String parsedAmount;
    public long timestamp;
    public boolean isSent;
    public boolean isDone;
}
