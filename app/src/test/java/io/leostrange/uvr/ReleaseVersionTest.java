package io.leostrange.uvr;
import org.junit.Test;
import static org.junit.Assert.*;
public class ReleaseVersionTest {
 @Test public void stableComparison(){assertTrue(ReleaseVersion.parse("v0.5.0").compareTo(ReleaseVersion.parse("0.5.0-alpha02"))>0);assertTrue(ReleaseVersion.parse("0.10.0").compareTo(ReleaseVersion.parse("0.9.9"))>0);}
 @Test public void tags(){assertNull(ReleaseVersion.parse("models-v1"));assertNull(ReleaseVersion.parse("v999999999999.0"));assertNotNull(ReleaseVersion.parse("v0.5.0-alpha01"));assertFalse(ReleaseVersion.parse("v0.5.0").prerelease);}
 @Test public void previousStable(){assertTrue(ReleaseVersion.parse("0.4.1").compareTo(ReleaseVersion.parse("0.5.0-alpha02"))<0);}
 @Test public void changelogCleanup(){assertEquals("• Feature\n• Link",GithubUpdates.clean("## **Feature**\n| table |\nSHA-256: abc\n[Link](https://example.com)"));}
}
