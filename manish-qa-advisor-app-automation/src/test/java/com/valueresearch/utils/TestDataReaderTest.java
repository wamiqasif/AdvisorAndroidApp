package com.valueresearch.utils;

import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.List;

/** Device-free unit tests for TestDataReader, run against testdata/sample.json. */
public class TestDataReaderTest {

    @Test(groups = {"unit"})
    public void getReturnsStringAtDottedPath() {
        Assert.assertEquals(TestDataReader.get("sample", "header.title"), "Sample");
    }

    @Test(groups = {"unit"})
    public void getListReturnsStringArray() {
        Assert.assertEquals(TestDataReader.getList("sample", "tabs"), List.of("One", "Two"));
    }

    @Test(groups = {"unit"})
    public void missingKeyThrowsWithPathInMessage() {
        IllegalStateException e = Assert.expectThrows(IllegalStateException.class,
                () -> TestDataReader.get("sample", "header.missing"));
        Assert.assertTrue(e.getMessage().contains("header.missing"), e.getMessage());
    }

    @Test(groups = {"unit"})
    public void missingFileThrowsWithFileNameInMessage() {
        IllegalStateException e = Assert.expectThrows(IllegalStateException.class,
                () -> TestDataReader.get("nope", "header.title"));
        Assert.assertTrue(e.getMessage().contains("nope.json"), e.getMessage());
    }

    @Test(groups = {"unit"})
    public void getOnArrayPathThrowsWrongType() {
        Assert.expectThrows(IllegalStateException.class, () -> TestDataReader.get("sample", "tabs"));
    }
}
