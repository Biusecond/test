package com.filetransfer;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.List;

/**
 * FileContentProcessor 单元测试
 */
public class FileContentProcessorTest {
    
    @Test
    public void testSplitIntoBlocks() {
        // 测试数据
        String testData = "Hello, World! This is a test file content.";
        byte[] fileContent = testData.getBytes();
        int blockSize = 10;
        
        // 分块
        List<FileContentProcessor.FileBlock> blocks = FileContentProcessor.splitIntoBlocks(fileContent, blockSize);
        
        // 验证结果
        assertEquals(5, blocks.size()); // 45字节 / 10字节 = 5块
        
        // 验证第一块
        FileContentProcessor.FileBlock firstBlock = blocks.get(0);
        assertEquals(1, firstBlock.getBlockNumber());
        assertEquals("Hello, Wor", new String(firstBlock.getContent()));
        assertFalse(firstBlock.isLastBlock());
        
        // 验证最后一块
        FileContentProcessor.FileBlock lastBlock = blocks.get(4);
        assertEquals(5, lastBlock.getBlockNumber());
        assertEquals("t.", new String(lastBlock.getContent()));
        assertTrue(lastBlock.isLastBlock());
    }
    
    @Test
    public void testSplitIntoBlocksEmpty() {
        byte[] emptyContent = new byte[0];
        List<FileContentProcessor.FileBlock> blocks = FileContentProcessor.splitIntoBlocks(emptyContent, 10);
        assertTrue(blocks.isEmpty());
    }
    
    @Test
    public void testSplitIntoBlocksExactSize() {
        byte[] content = new byte[20];
        for (int i = 0; i < 20; i++) {
            content[i] = (byte) i;
        }
        
        List<FileContentProcessor.FileBlock> blocks = FileContentProcessor.splitIntoBlocks(content, 10);
        assertEquals(2, blocks.size());
        
        // 第一块
        assertFalse(blocks.get(0).isLastBlock());
        assertEquals(10, blocks.get(0).getContent().length);
        
        // 第二块
        assertTrue(blocks.get(1).isLastBlock());
        assertEquals(10, blocks.get(1).getContent().length);
    }
    
    @Test
    public void testCalculateMD5() {
        String testData = "Hello, World!";
        byte[] content = testData.getBytes();
        
        String md5 = FileContentProcessor.calculateMD5(content);
        assertNotNull(md5);
        assertEquals(32, md5.length()); // MD5是32位十六进制字符串
        assertTrue(md5.matches("[0-9a-f]+"));
    }
    
    @Test
    public void testVerifyMD5() {
        String testData = "Hello, World!";
        byte[] content = testData.getBytes();
        
        String md5 = FileContentProcessor.calculateMD5(content);
        assertTrue(FileContentProcessor.verifyMD5(content, md5));
        assertFalse(FileContentProcessor.verifyMD5(content, "invalid_md5"));
    }
    
    @Test
    public void testGenerateFilenameWithMD5() {
        String originalFilename = "test.txt";
        String md5Hash = "d41d8cd98f00b204e9800998ecf8427e";
        
        String filenameWithMD5 = FileContentProcessor.generateFilenameWithMD5(originalFilename, md5Hash);
        assertEquals("test_" + md5Hash + ".txt", filenameWithMD5);
    }
    
    @Test
    public void testExtractOriginalFilename() {
        String filenameWithMD5 = "test_d41d8cd98f00b204e9800998ecf8427e.txt";
        String originalFilename = FileContentProcessor.extractOriginalFilename(filenameWithMD5);
        assertEquals("test.txt", originalFilename);
    }
    
    @Test
    public void testIsSupportedFileType() {
        assertTrue(FileContentProcessor.isSupportedFileType("test.jpg"));
        assertTrue(FileContentProcessor.isSupportedFileType("test.bmp"));
        assertTrue(FileContentProcessor.isSupportedFileType("test.gif"));
        assertTrue(FileContentProcessor.isSupportedFileType("test.lst"));
        assertTrue(FileContentProcessor.isSupportedFileType("test.wmv"));
        
        assertFalse(FileContentProcessor.isSupportedFileType("test.txt"));
        assertFalse(FileContentProcessor.isSupportedFileType("test.pdf"));
        assertFalse(FileContentProcessor.isSupportedFileType(""));
        assertFalse(FileContentProcessor.isSupportedFileType(null));
    }
}