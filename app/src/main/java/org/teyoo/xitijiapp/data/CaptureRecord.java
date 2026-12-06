package org.teyoo.xitijiapp.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/** 拍题保存后的图片元信息（图片本体在 MediaStore）。 */
@Entity(tableName = "capture_records")
public class CaptureRecord {
    @PrimaryKey(autoGenerate = true)
    public long id;

    public String subject;
    @NonNull
    public String method = "单题";
    public String imageUri;
    public String displayName;
    public String mimeType = "image/jpeg";
    public int width;
    public int height;
    public long sizeBytes;
    public long createdAt;
}
