package com.hzx.market.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import static com.hzx.market.common.Api.error;

@Service
public class ImageStore {
    private final Path dir;
    public ImageStore(@Value("${market.upload-dir:./uploads}") String path) {
        dir=Path.of(path).toAbsolutePath().normalize();
    }

    public static void checkOwner(long uid,String purpose,String key) {
        if (!key.matches(uid+"-"+purpose+"-[0-9a-f-]{36}\\.png"))
            throw error(403,"FORBIDDEN","图片不属于本账号或用途不符");
    }

    public String save(long uid,String purpose,MultipartFile file) throws IOException {
        if(!Set.of("AVATAR","PRODUCT","DISPUTE","REPORT","APPEAL").contains(purpose))
            throw error(400,"VALIDATION_FAILED","请选择图片用途");
        String key=uid+"-"+purpose+"-"+UUID.randomUUID()+".png";
        BufferedImage pixels;
        try(var stream=file.getInputStream();var in=ImageIO.createImageInputStream(stream)) {
            var readers=ImageIO.getImageReaders(in);
            if(!readers.hasNext()) throw new IOException();
            var reader=readers.next();
            try {
                reader.setInput(in);
                if(!Set.of("png","jpeg").contains(reader.getFormatName().toLowerCase(Locale.ROOT))
                    || (long)reader.getWidth(0)*reader.getHeight(0)>16000000L) throw new IOException();
                pixels=reader.read(0);
            } finally { reader.dispose(); }
        } catch(IOException | IllegalArgumentException ex) {
            throw error(400,"BAD_IMAGE","请上传有效的 JPG 或 PNG 图片（最多 1600 万像素）");
        }
        Files.createDirectories(dir);
        ImageIO.write(pixels,"png",dir.resolve(key).toFile());
        return key;
    }

    public Path find(String key) {
        if(!key.matches("[0-9]+-[A-Z]+-[0-9a-f-]{36}\\.png") || !Files.isRegularFile(dir.resolve(key)))
            throw error(404,"UNAVAILABLE","图片不存在");
        return dir.resolve(key);
    }
}
