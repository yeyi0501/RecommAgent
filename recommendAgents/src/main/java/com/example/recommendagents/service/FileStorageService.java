package com.example.recommendagents.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;


/**
 * 文件存储服务
 * 负责处理文件上传、存储、检索等操作
 */
@Service
public class FileStorageService {

    // 从配置文件读取存储路径，默认为项目根目录下的 "uploads"
    @Value("${file.upload-dir:./uploads}")
    private String uploadDir;

    private Path rootLocation;

    @PostConstruct
    public void init() {
        try {
            // 将相对路径转换为绝对路径
            this.rootLocation = Paths.get(uploadDir).toAbsolutePath().normalize();
            // 如果目录不存在则创建
            Files.createDirectories(this.rootLocation);
            System.out.println(">>> [Storage] 文件存储目录已就绪: " + this.rootLocation);
        } catch (IOException e) {
            throw new RuntimeException("无法创建存储目录", e);
        }
    }

    /**
     * 保存文件到磁盘
     * @return 存储后的文件名 (UUID化)
     */
    public String store(MultipartFile file) {
        String originalFilename = StringUtils.cleanPath(file.getOriginalFilename());
        try {
            if (file.isEmpty()) {
                throw new RuntimeException("无法存储空文件: " + originalFilename);
            }
            if (originalFilename.contains("..")) {
                throw new RuntimeException("文件名包含非法路径: " + originalFilename);
            }

            // 生成唯一文件名，防止覆盖
            String fileExtension = "";
            int dotIndex = originalFilename.lastIndexOf('.');
            if (dotIndex > 0) {
                fileExtension = originalFilename.substring(dotIndex);
            }
            String storedFilename = UUID.randomUUID().toString() + fileExtension;

            // 目标路径
            Path targetLocation = this.rootLocation.resolve(storedFilename);

            // 执行复制 (如果存在则覆盖)
            try (InputStream inputStream = file.getInputStream()) {
                Files.copy(inputStream, targetLocation, StandardCopyOption.REPLACE_EXISTING);
            }

            return storedFilename;
        } catch (IOException e) {
            throw new RuntimeException("存储文件失败: " + originalFilename, e);
        }
    }

    /**
     * 加载文件为 Resource (供 Spring AI 读取)
     */
    public Resource loadAsResource(String filename) {
        try {
            Path file = this.rootLocation.resolve(filename).normalize();
            Resource resource = new UrlResource(file.toUri());
            if (resource.exists() || resource.isReadable()) {
                return resource;
            } else {
                throw new RuntimeException("无法读取文件: " + filename);
            }
        } catch (MalformedURLException e) {
            throw new RuntimeException("文件路径错误: " + filename, e);
        }
    }

    /**
     * 获取文件的绝对路径字符串
     */
    public Path load(String filename) {
        return rootLocation.resolve(filename);
    }
}