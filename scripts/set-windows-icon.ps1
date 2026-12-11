param(
    [Parameter(Mandatory = $true)][string]$ExecutablePath,
    [Parameter(Mandatory = $true)][string]$IconPath
)

$ErrorActionPreference = 'Stop'

Add-Type -TypeDefinition @'
using System;
using System.Collections.Generic;
using System.ComponentModel;
using System.IO;
using System.Runtime.InteropServices;

public static class OpenTvWindowsIcon
{
    private static readonly IntPtr IconType = new IntPtr(3);
    private static readonly IntPtr IconGroupType = new IntPtr(14);
    private const uint LoadAsDataFile = 0x00000002;

    private delegate bool ResourceNameCallback(IntPtr module, IntPtr type, IntPtr name, IntPtr context);
    private delegate bool ResourceLanguageCallback(IntPtr module, IntPtr type, IntPtr name, ushort language, IntPtr context);

    [DllImport("kernel32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
    private static extern IntPtr LoadLibraryEx(string file, IntPtr reserved, uint flags);

    [DllImport("kernel32.dll", SetLastError = true)]
    private static extern bool FreeLibrary(IntPtr module);

    [DllImport("kernel32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
    private static extern bool EnumResourceNames(IntPtr module, IntPtr type, ResourceNameCallback callback, IntPtr context);

    [DllImport("kernel32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
    private static extern bool EnumResourceLanguages(IntPtr module, IntPtr type, IntPtr name, ResourceLanguageCallback callback, IntPtr context);

    [DllImport("kernel32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
    private static extern IntPtr BeginUpdateResource(string file, bool deleteExistingResources);

    [DllImport("kernel32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
    private static extern bool UpdateResource(IntPtr update, IntPtr type, IntPtr name, ushort language, byte[] data, uint size);

    [DllImport("kernel32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
    private static extern bool EndUpdateResource(IntPtr update, bool discard);

    private sealed class IconFrame
    {
        public byte[] DirectoryEntry;
        public byte[] Image;
        public ushort ResourceId;
    }

    public static void SetIcon(string executable, string icon)
    {
        var frames = ReadIcon(File.ReadAllBytes(icon));
        var groups = new List<IntPtr>();
        var languages = new List<ushort>();
        var usedIconIds = new HashSet<long>();
        var module = LoadLibraryEx(executable, IntPtr.Zero, LoadAsDataFile);
        if (module == IntPtr.Zero) throw new Win32Exception(Marshal.GetLastWin32Error());
        try
        {
            if (!EnumResourceNames(module, IconGroupType, (handle, type, name, context) =>
            {
                groups.Add(name);
                return true;
            }, IntPtr.Zero)) throw new Win32Exception(Marshal.GetLastWin32Error());
            if (groups.Count != 1 || groups[0].ToInt64() < 1 || groups[0].ToInt64() > ushort.MaxValue)
                throw new InvalidDataException("Expected one numeric application icon group in the upstream executable.");
            if (!EnumResourceLanguages(module, IconGroupType, groups[0], (handle, type, name, language, context) =>
            {
                languages.Add(language);
                return true;
            }, IntPtr.Zero)) throw new Win32Exception(Marshal.GetLastWin32Error());
            if (!EnumResourceNames(module, IconType, (handle, type, name, context) =>
            {
                usedIconIds.Add(name.ToInt64());
                return true;
            }, IntPtr.Zero)) throw new Win32Exception(Marshal.GetLastWin32Error());
        }
        finally { FreeLibrary(module); }

        int nextId = 1;
        foreach (var frame in frames)
        {
            while (usedIconIds.Contains(nextId)) nextId++;
            if (nextId > ushort.MaxValue) throw new InvalidDataException("No unused icon resource IDs.");
            frame.ResourceId = (ushort)nextId++;
        }

        byte[] groupData;
        using (var stream = new MemoryStream())
        using (var writer = new BinaryWriter(stream))
        {
            writer.Write((ushort)0);
            writer.Write((ushort)1);
            writer.Write((ushort)frames.Count);
            foreach (var frame in frames)
            {
                writer.Write(frame.DirectoryEntry);
                writer.Write(frame.ResourceId);
            }
            groupData = stream.ToArray();
        }

        var update = BeginUpdateResource(executable, false);
        if (update == IntPtr.Zero) throw new Win32Exception(Marshal.GetLastWin32Error());
        bool discard = true;
        try
        {
            foreach (ushort language in languages)
            {
                foreach (var frame in frames)
                {
                    if (!UpdateResource(update, IconType, new IntPtr(frame.ResourceId), language, frame.Image, (uint)frame.Image.Length))
                        throw new Win32Exception(Marshal.GetLastWin32Error());
                }
                if (!UpdateResource(update, IconGroupType, groups[0], language, groupData, (uint)groupData.Length))
                    throw new Win32Exception(Marshal.GetLastWin32Error());
            }
            discard = false;
        }
        finally
        {
            if (!EndUpdateResource(update, discard) && !discard)
                throw new Win32Exception(Marshal.GetLastWin32Error());
        }
    }

    private static List<IconFrame> ReadIcon(byte[] bytes)
    {
        if (bytes.Length < 6 || BitConverter.ToUInt16(bytes, 0) != 0 || BitConverter.ToUInt16(bytes, 2) != 1)
            throw new InvalidDataException("Not a Windows icon file.");
        int count = BitConverter.ToUInt16(bytes, 4);
        int directoryLength = 6 + count * 16;
        if (count == 0 || directoryLength > bytes.Length) throw new InvalidDataException("Invalid icon frame directory.");
        var frames = new List<IconFrame>(count);
        for (int index = 0; index < count; index++)
        {
            int entryOffset = 6 + 16 * index;
            uint size = BitConverter.ToUInt32(bytes, entryOffset + 8);
            uint imageOffset = BitConverter.ToUInt32(bytes, entryOffset + 12);
            if (size == 0 || imageOffset < directoryLength || (long)imageOffset + size > bytes.LongLength)
                throw new InvalidDataException("Invalid icon frame range.");
            var entry = new byte[12];
            var image = new byte[(int)size];
            Buffer.BlockCopy(bytes, entryOffset, entry, 0, entry.Length);
            Buffer.BlockCopy(bytes, (int)imageOffset, image, 0, image.Length);
            frames.Add(new IconFrame { DirectoryEntry = entry, Image = image });
        }
        return frames;
    }
}
'@

$openTvExecutable = (Resolve-Path -LiteralPath $ExecutablePath).Path
$openTvIcon = (Resolve-Path -LiteralPath $IconPath).Path
[OpenTvWindowsIcon]::SetIcon($openTvExecutable, $openTvIcon)
