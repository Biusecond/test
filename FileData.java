import java.io.Serializable;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * 文件数据对象
 */
public class FileData implements Serializable {
    
    private static final long serialVersionUID = 1L;
    
    private String filename;        // 原始文件名
    private byte[] content;         // 文件内容
    private boolean useMD5;         // 是否使用MD5校验
    
    public FileData(String filename, byte[] content, boolean useMD5) {
        this.filename = filename;
        this.content = content;
        this.useMD5 = useMD5;
    }
    
    public FileData(String filename, byte[] content) {
        this(filename, content, false);
    }
    
    public String getFilename() {
        return filename;
    }
    
    public byte[] getContent() {
        return content;
    }
    
    public boolean isUseMD5() {
        return useMD5;
    }
    
    /**
     * 获取传输文件名（带MD5或不带）
     */
    public String getTransferFilename() {
        if (!useMD5) {
            return filename;
        }
        
        // 计算MD5
        String md5 = calculateMD5(content);
        
        // 分离文件名和扩展名
        int dotIndex = filename.lastIndexOf('.');
        if (dotIndex > 0) {
            String name = filename.substring(0, dotIndex);
            String extension = filename.substring(dotIndex);
            return name + "_" + md5 + extension;
        } else {
            return filename + "_" + md5;
        }
    }
    
    /**
     * 计算MD5校验码
     */
    private String calculateMD5(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] hash = md.digest(data);
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("MD5算法不可用", e);
        }
    }
    
    /**
     * 获取文件大小
     */
    public int getSize() {
        return content != null ? content.length : 0;
    }
}
