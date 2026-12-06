package org.teyoo.xitijiapp.data;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import java.util.List;

@Dao
public interface CaptureRecordDao {
    @Insert
    long insert(CaptureRecord record);

    @Query("SELECT * FROM capture_records ORDER BY createdAt DESC")
    List<CaptureRecord> getAll();

    @Query("SELECT COUNT(*) FROM capture_records")
    int count();

    @Query("DELETE FROM capture_records")
    void deleteAll();

    @Query("DELETE FROM capture_records WHERE id = :id")
    int deleteById(long id);
}
