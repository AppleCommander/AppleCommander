import org.applecommander.archive.binscii.BinSCIIFileStoreFactory;
import org.applecommander.os.gamedos.GameDOSFileStoreFactory;

// NOTE: In an effort to keep the module consistent, all the class names should be fully qualified and no imports.
//       (There are some duplicative names at this time, so this keeps it consistent.)
module org.applecommander.api {
    requires java.desktop;
    requires java.logging;
    requires com.google.gson;
    requires org.apache.commons.csv;
    requires org.applecommander.shrinkit;
    requires org.applecommander.disassembler;
    requires org.applecommander.bastools;
    requires com.google.common;
    requires org.applecommander.applesingle;
    requires org.apache.commons.lang3;
    requires com.github.librepdf.openpdf;
    requires de.siegmar.fastcsv;

    // Legacy APIs
    exports com.webcodepro.applecommander.storage;
    exports com.webcodepro.applecommander.storage.compare;
    exports com.webcodepro.applecommander.storage.filters;
    exports com.webcodepro.applecommander.storage.filters.imagehandlers;
    exports com.webcodepro.applecommander.storage.os.cpm;
    exports com.webcodepro.applecommander.storage.os.dos33;
    exports com.webcodepro.applecommander.storage.os.gutenberg;
    exports com.webcodepro.applecommander.storage.os.nakedos;
    exports com.webcodepro.applecommander.storage.os.pascal;
    exports com.webcodepro.applecommander.storage.os.prodos;
    exports com.webcodepro.applecommander.storage.os.rdos;
    exports com.webcodepro.applecommander.ui;
    exports com.webcodepro.applecommander.util;
    exports com.webcodepro.applecommander.util.readerwriter;
    exports com.webcodepro.applecommander.util.filestreamer;

    // FormattedDisk discovery mechanisms
    uses com.webcodepro.applecommander.storage.DiskFactory;
    provides com.webcodepro.applecommander.storage.DiskFactory
        with com.webcodepro.applecommander.storage.os.cpm.CpmDiskFactory,
             com.webcodepro.applecommander.storage.os.dos33.DosDiskFactory,
             com.webcodepro.applecommander.storage.os.gutenberg.GutenbergDiskFactory,
             com.webcodepro.applecommander.storage.os.nakedos.NakedosDiskFactory,
             com.webcodepro.applecommander.storage.os.pascal.PascalDiskFactory,
             com.webcodepro.applecommander.storage.os.prodos.ProdosDiskFactory,
             com.webcodepro.applecommander.storage.os.rdos.RdosDiskFactory;

    // Revised APIs
    exports org.applecommander.archive.aaf;
    exports org.applecommander.archive.binaryii;
    exports org.applecommander.archive.binscii;
    exports org.applecommander.archive.shrinkit;
    exports org.applecommander.archive.zip;
    exports org.applecommander.capability;
    exports org.applecommander.change;
    exports org.applecommander.converter;
    exports org.applecommander.device;
    exports org.applecommander.device.nibble;
    exports org.applecommander.exception;
    exports org.applecommander.filestore;
    exports org.applecommander.hint;
    exports org.applecommander.image;
    exports org.applecommander.os;
    exports org.applecommander.os.dos;
    exports org.applecommander.os.gamedos;
    exports org.applecommander.os.gutenberg;
    exports org.applecommander.os.pascal;
    exports org.applecommander.os.rdos;
    exports org.applecommander.os.usdos;
    exports org.applecommander.resource;
    exports org.applecommander.source;
    exports org.applecommander.transfer;
    exports org.applecommander.ui;
    exports org.applecommander.usage;
    exports org.applecommander.util;
    exports org.applecommander.generator;

    // FileStore discovery mechanisms
    uses org.applecommander.filestore.FileStoreFactory;
    provides org.applecommander.filestore.FileStoreFactory
        with org.applecommander.archive.aaf.AppleArchiveFormatFileStoreFactory,
             org.applecommander.archive.binaryii.BinaryIIFileStoreFactory,
                BinSCIIFileStoreFactory,
             org.applecommander.archive.shrinkit.ShrinkitFileStoreFactory,
             org.applecommander.archive.zip.ZipFileStoreFactory,
                GameDOSFileStoreFactory,
             org.applecommander.os.gutenberg.GutenbergFileStoreFactory,
             org.applecommander.os.nakedos.NakedOSFileStoreFactory,
             org.applecommander.os.pascal.PascalFileStoreFactory,
             org.applecommander.os.rdos.RDOSFileStoreFactory,
             org.applecommander.os.usdos.USDOSFileStoreFactory,
             // Legacy shim
             com.webcodepro.applecommander.storage.DiskFileStoreFactory;

    // Source discovery mechanisms
    uses org.applecommander.source.Source.Factory;
    provides org.applecommander.source.Source.Factory
             // These are "fromObject" sources
        with org.applecommander.source.FileSource.Factory,
             com.webcodepro.applecommander.storage.FileEntrySource.Factory,
             org.applecommander.source.FileEntrySource.Factory,
             // These are "fromSource" (wrapper) sources
             org.applecommander.image.DiskCopyImage.Factory,
             org.applecommander.image.UniversalDiskImage.Factory,
             com.webcodepro.applecommander.storage.ShrinkitSourceFactory;
}
