import React, { useState } from 'react';
import { CameraOff, User } from 'lucide-react';
import { Modal, ModalBody } from '@/components/ui/Modal';
import { useGetAttendancePhotoQuery } from '../attendanceAPI';
import { stColours } from '../attendanceRules';
import { photoIssueText, withoutPhoto } from '../camera';
import type { CheckPhoto } from '../types';

/**
 * The photo of a check-in or check-out: a small picture that opens larger, "No photo" with the
 * reason, or nothing for a day from before photos were taken. The picture is read with the
 * sign-in, never from a public address.
 */
export const PhotoThumb: React.FC<{
  photo?: CheckPhoto | null;
  /** Whose and when, for the large picture: "Asha · In 9:42 AM". */
  title: string;
  /** Pixels, both ways. */
  size?: number;
}> = ({ photo, title, size = 40 }) => {
  if (!photo) {return null;}
  if (withoutPhoto(photo)) {
    return (
      <span
        title={`Without a photo: ${photoIssueText(photo.issue)}`}
        className="inline-flex items-center gap-1 rounded-full font-semibold whitespace-nowrap px-1.5 py-[1px] text-[10.5px]"
        style={stColours('lost')}
      >
        <CameraOff size={11} />
        No photo
      </span>
    );
  }
  return <Picture id={photo.id} title={title} size={size} />;
};

const Picture: React.FC<{ id: number; title: string; size: number }> = ({ id, title, size }) => {
  const [open, setOpen] = useState(false);
  // currentData, not data: while another day's photo loads (or fails) the last one must not stand in for it.
  const { currentData: data, isError } = useGetAttendancePhotoQuery(id);
  const box =
    'shrink-0 rounded-[9px] overflow-hidden border border-background-600 bg-background-700 flex items-center justify-center text-text-500';
  if (!data) {
    return (
      <span
        className={box}
        style={{ width: size, height: size }}
        title={isError ? 'The photo could not be loaded' : 'Loading the photo…'}
      >
        {isError ? <CameraOff size={15} /> : <User size={15} />}
      </span>
    );
  }
  return (
    <>
      <button
        type="button"
        onClick={(e) => {
          e.stopPropagation();
          setOpen(true);
        }}
        title={`Photo · ${title}. Click to enlarge.`}
        className={`${box} hover:ring-1 hover:ring-primary-600`}
        style={{ width: size, height: size }}
      >
        <img src={data} alt={title} className="w-full h-full object-cover" />
      </button>
      <Modal isOpen={open} onClose={() => setOpen(false)} title={title} size="sm">
        <ModalBody>
          <img src={data} alt={title} className="mx-auto max-h-[70vh] max-w-full rounded-[12px]" />
        </ModalBody>
      </Modal>
    </>
  );
};
